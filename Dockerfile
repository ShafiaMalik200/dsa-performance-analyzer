FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY . .
RUN chmod +x build.sh && ./build.sh
ENV PORT=10000
EXPOSE 10000
CMD ["sh", "-c", "java -Xmx1g -cp out com.dsa.analyzer.web.WebServer --port ${PORT:-10000}"]
