import { useEffect, useRef } from "react";
import { Highlight, themes } from "prism-react-renderer";
import Prism from "prismjs";
import "prismjs/components/prism-java";
import "prismjs/components/prism-json";

interface CodeViewerProps {
    code: string;
    language: "java" | "json";
    focusedLine?: number;
    label: string;
}

/** Syntax coloring never rewrites the source text or its indentation. */
export function CodeViewer({ code, language, focusedLine = -1, label }: CodeViewerProps) {
    const activeLine = useRef<HTMLSpanElement>(null);
    useEffect(() => {
        activeLine.current?.scrollIntoView({ block: "center", behavior: "instant" });
    }, [focusedLine, code]);

    return (
        <Highlight prism={Prism} theme={themes.vsDark} code={code} language={language}>
            {({ tokens, getTokenProps }) => (
                <pre className="source-code" aria-label={label}>
                    <code>
                        {tokens.map((line, index) => (
                            <span
                                key={index}
                                className={`code-line ${index === focusedLine ? "active-line" : ""}`}
                                ref={index === focusedLine ? activeLine : undefined}
                            >
                                <span className="line-number" aria-hidden="true">
                                    {index + 1}
                                </span>
                                {line.map((token, tokenIndex) => (
                                    <span key={tokenIndex} {...getTokenProps({ token })} />
                                ))}
                            </span>
                        ))}
                    </code>
                </pre>
            )}
        </Highlight>
    );
}
