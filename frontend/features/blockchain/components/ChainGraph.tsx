import { useMemo } from "react";
import { Background, Panel as FlowPanel, Position, ReactFlow, useReactFlow } from "@xyflow/react";
import type { Node } from "@xyflow/react";
import { Button } from "@/shared/ui/button";
import { Blocks, CircleCheck, Maximize2, ZoomIn, ZoomOut } from "lucide-react";
import { Badge } from "@/shared/ui/badge";
import { Alert, AlertTitle } from "@/shared/ui/alert";
import { Panel } from "../../../shared/ui/Panel";
import type { Block, ValidationReport } from "../types";

interface ChainGraphProps {
    viewKey: number;
    blocks: Block[];
    selectedIndex: number;
    report: ValidationReport | null;
    hasMore: boolean;
    busy: boolean;
    onSelect: (index: number) => void;
    onLoadMore: () => void;
}

function GraphControls() {
    const { zoomIn, zoomOut, fitView } = useReactFlow();
    return (
        <FlowPanel position="bottom-left">
            <div
                className="flex gap-1 rounded-lg border bg-background p-1 shadow-sm"
                role="group"
                aria-label="Controles del grafo"
            >
                <Button
                    variant="ghost"
                    size="icon-sm"
                    aria-label="Acercar"
                    title="Acercar"
                    onClick={() => void zoomIn()}
                >
                    <ZoomIn />
                </Button>
                <Button
                    variant="ghost"
                    size="icon-sm"
                    aria-label="Alejar"
                    title="Alejar"
                    onClick={() => void zoomOut()}
                >
                    <ZoomOut />
                </Button>
                <Button
                    variant="ghost"
                    size="icon-sm"
                    aria-label="Ajustar cadena"
                    title="Ajustar cadena"
                    onClick={() => void fitView({ maxZoom: 1 })}
                >
                    <Maximize2 />
                </Button>
            </div>
        </FlowPanel>
    );
}

export function ChainGraph({
    viewKey,
    blocks,
    selectedIndex,
    report,
    hasMore,
    busy,
    onSelect,
    onLoadMore,
}: ChainGraphProps) {
    const nodes = useMemo<Node[]>(
        () =>
            blocks.map((block, position) => {
                const status = report?.blocks.find((item) => item.index === block.index)?.status;
                return {
                    id: String(block.index),
                    position: { x: position * 230, y: 25 },
                    sourcePosition: Position.Right,
                    targetPosition: Position.Left,
                    data: {
                        label: (
                            <div>
                                <strong>
                                    {block.index === 0 ? "Génesis" : `Bloque #${block.index}`}
                                </strong>
                                <code>{block.hash.slice(0, 14)}…</code>
                                <small>
                                    {status === "VALID"
                                        ? "Verificado"
                                        : (status ?? "Sin verificar")}
                                </small>
                            </div>
                        ),
                    },
                    selected: block.index === selectedIndex,
                    className: status === "INVALID" || status === "DEPENDENT" ? "invalid-node" : "",
                };
            }),
        [blocks, selectedIndex, report],
    );

    const edges = useMemo(
        () =>
            blocks.slice(1).map((block, position) => ({
                id: `${blocks[position].index}-${block.index}`,
                source: String(blocks[position].index),
                target: String(block.index),
                label: "previousHash",
                style: {
                    stroke:
                        block.previousHash === blocks[position].hash
                            ? "var(--muted-foreground)"
                            : "var(--destructive)",
                },
            })),
        [blocks],
    );

    return (
        <Panel
            title="Cadena de bloques"
            eyebrow="ESTADO PERSISTIDO"
            icon={Blocks}
            className="chain-panel"
            action={<Badge variant="secondary">{blocks.length} cargados</Badge>}
        >
            {report && (
                <Alert
                    variant={report.valid ? "default" : "destructive"}
                    className="rounded-none border-x-0 border-t-0"
                    role="status"
                >
                    {report.valid && <CircleCheck />}
                    <AlertTitle>
                        {report.valid
                            ? "La cadena completa es válida."
                            : `Alteración detectada desde el bloque ${report.firstInvalidIndex}.`}
                    </AlertTitle>
                </Alert>
            )}
            <div className="chain-canvas">
                <ReactFlow
                    key={viewKey}
                    nodes={nodes}
                    edges={edges}
                    fitView
                    fitViewOptions={{ maxZoom: 1 }}
                    minZoom={0.1}
                    nodesDraggable={false}
                    nodesConnectable={false}
                    onNodeClick={(_, node) => onSelect(Number(node.id))}
                >
                    <Background color="var(--border)" gap={20} />
                    <GraphControls />
                </ReactFlow>
                {blocks.length === 0 && (
                    <p className="empty-canvas">Esperando los bloques de Spring Boot…</p>
                )}
            </div>
            {hasMore && (
                <Button variant="outline" className="m-3" disabled={busy} onClick={onLoadMore}>
                    Cargar siguientes bloques
                </Button>
            )}
        </Panel>
    );
}
