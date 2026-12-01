import { AlertDialog } from "radix-ui";
import { Trash2 } from "lucide-react";
import { Button } from "@/shared/ui/button";

interface LabResetControlsProps {
    disabled: boolean;
    busy: boolean;
    onReset: () => void;
}

export function LabResetControls({ disabled, busy, onReset }: LabResetControlsProps) {
    return (
        <section className="space-y-2" aria-label="Reinicio del laboratorio">
            <AlertDialog.Root>
                <AlertDialog.Trigger asChild>
                    <Button variant="destructive" className="w-full" disabled={disabled || busy}>
                        <Trash2 /> {busy ? "Reiniciando laboratorio…" : "Reiniciar al génesis"}
                    </Button>
                </AlertDialog.Trigger>
                <AlertDialog.Portal>
                    <AlertDialog.Overlay className="fixed inset-0 z-50 bg-black/70" />
                    <AlertDialog.Content className="fixed left-1/2 top-1/2 z-50 grid w-[calc(100%-2rem)] max-w-lg -translate-x-1/2 -translate-y-1/2 gap-4 rounded-xl border bg-background p-6 shadow-lg">
                        <AlertDialog.Title className="text-lg font-semibold">
                            Borrar historial y recrear el génesis
                        </AlertDialog.Title>
                        <AlertDialog.Description className="text-sm leading-relaxed text-muted-foreground">
                            Se eliminarán todos los bloques y sus trazas anteriores de PostgreSQL.
                            Quedará un nuevo génesis con índice 0 y podrás crear desde el bloque 1.
                            Esta acción no se puede deshacer. Las claves y la telemetría de Jaeger y
                            Prometheus se conservan.
                        </AlertDialog.Description>
                        <div className="flex flex-wrap justify-end gap-2">
                            <AlertDialog.Cancel asChild>
                                <Button variant="outline">Cancelar</Button>
                            </AlertDialog.Cancel>
                            <AlertDialog.Action asChild>
                                <Button variant="destructive" onClick={onReset}>
                                    Borrar y reiniciar
                                </Button>
                            </AlertDialog.Action>
                        </div>
                    </AlertDialog.Content>
                </AlertDialog.Portal>
            </AlertDialog.Root>
            <p className="text-sm text-muted-foreground">
                Borra el historial guardado para comenzar otra prueba desde el bloque 1.
            </p>
        </section>
    );
}
