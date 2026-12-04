FROM eclipse-temurin:17-jdk

WORKDIR /app

COPY lib/mysql-connector-j.jar /app/lib/mysql-connector-j.jar
COPY src /app/src

RUN mkdir -p out && javac -cp "lib/mysql-connector-j.jar" -d out src/*.java

ENV PORT=8080

EXPOSE 8080

CMD ["java", "-cp", "out:lib/mysql-connector-j.jar", "Main"]
