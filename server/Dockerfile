FROM eclipse-temurin:17-jre
WORKDIR /app
COPY target/somtop-server-*.jar app.jar
EXPOSE 8080
ENV TZ=Asia/Shanghai
ENTRYPOINT ["java","-Xms2g","-Xmx3g","-XX:+UseG1GC","-XX:+HeapDumpOnOutOfMemoryError","-XX:HeapDumpPath=/app/logs","-jar","app.jar"]
