FROM busybox:1.37.0-musl AS health
RUN mkdir -p /data && chown 10001:10001 /data

FROM jaegertracing/jaeger:2.23.0
COPY --from=health /bin/busybox /busybox
COPY --from=health --chown=10001:10001 /data /var/lib/jaeger
HEALTHCHECK --interval=10s --timeout=3s --start-period=20s --retries=6 CMD ["/busybox", "wget", "-q", "-O", "/dev/null", "http://127.0.0.1:13133/status"]
