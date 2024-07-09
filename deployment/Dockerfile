FROM tw-base-java.arti.tw.ee/tw-base-java:17.0 as builder
COPY build/libs/auto-transfer*.jar ./service.jar
RUN java -Djarmode=layertools -jar service.jar extract

FROM tw-base-java.arti.tw.ee/tw-base-java:17.0
COPY --from=builder /app/artifacts/dependencies/ ./
COPY --from=builder /app/artifacts/spring-boot-loader/ ./
COPY --from=builder /app/artifacts/tw-dependencies/ ./
COPY --from=builder /app/artifacts/application/ ./
ENTRYPOINT ["/app/entrypoint.sh", "-cp" , "/app/artifacts", "org.springframework.boot.loader.launch.JarLauncher"]
