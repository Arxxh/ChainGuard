import type { Metadata } from "next";
import type { ReactNode } from "react";
import "@xyflow/react/dist/style.css";
import "./globals.css";
import "../shared/ui/styles.css";
import "../features/blockchain/styles.css";
import "../features/backend-debugger/styles.css";

export const metadata: Metadata = {
    title: "ChainGuard · Backend en ejecución",
    description: "Inspector local de métodos Java, SQL y transacciones reales.",
};

export default function RootLayout({ children }: { children: ReactNode }) {
    return (
        <html lang="es" className="dark">
            <body>{children}</body>
        </html>
    );
}
