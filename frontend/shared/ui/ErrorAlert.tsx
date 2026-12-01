import { CircleAlert } from "lucide-react";
import { Alert, AlertDescription, AlertTitle } from "./alert";

interface ErrorAlertProps {
    message: string;
    title?: string;
    className?: string;
}

export function ErrorAlert({ message, title = "Revisa la operación", className }: ErrorAlertProps) {
    return (
        <Alert variant="destructive" className={className}>
            <CircleAlert />
            <AlertTitle>{title}</AlertTitle>
            <AlertDescription>{message}</AlertDescription>
        </Alert>
    );
}
