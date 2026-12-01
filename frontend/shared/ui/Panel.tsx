import { useId } from "react";
import type { ReactNode } from "react";
import type { LucideIcon } from "lucide-react";
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from "./card";
import { cn } from "cn";

interface PanelProps {
    title: string;
    eyebrow: string;
    icon: LucideIcon;
    action?: ReactNode;
    className?: string;
    children: ReactNode;
}

export function Panel({
    title,
    eyebrow,
    icon: Icon,
    action,
    className = "",
    children,
}: PanelProps) {
    const titleId = useId();
    return (
        <Card
            className={cn("gap-0 overflow-hidden py-0", className)}
            role="region"
            aria-labelledby={titleId}
        >
            <CardHeader className="border-b px-5 py-4">
                <CardDescription className="text-xs tracking-wider">{eyebrow}</CardDescription>
                <CardTitle>
                    <h2 id={titleId} className="flex items-center gap-2 text-base font-semibold">
                        <Icon size={18} /> {title}
                    </h2>
                </CardTitle>
                {action && <CardAction>{action}</CardAction>}
            </CardHeader>
            <CardContent className="min-w-0 p-0">{children}</CardContent>
        </Card>
    );
}
