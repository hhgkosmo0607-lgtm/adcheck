# 백엔드 배포 이미지: Spring Boot + 카드 렌더링용 크로미움(Playwright)
# 빌드: docker build -t briefly-backend backend
# 실행: docker run -p 8080:8080 --env-file backend.env briefly-backend  (환경 변수는 README "실제 서비스로 띄울 때")

FROM eclipse-temurin:25-jdk-noble AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
# 윈도우에서 받은 저장소면 줄바꿈이 CRLF일 수 있어 CR(0x0d)을 지운다
RUN sed -i 's/\x0d$//' gradlew && chmod +x gradlew && ./gradlew --no-daemon dependencies -q > /dev/null
COPY src src
RUN ./gradlew --no-daemon bootJar -x test && cp build/libs/*-SNAPSHOT.jar /app.jar

FROM eclipse-temurin:25-jre-noble
WORKDIR /app
ENV PLAYWRIGHT_BROWSERS_PATH=/ms-playwright
COPY --from=build /app.jar app.jar
# 크로미움과 실행에 필요한 리눅스 패키지를 이미지에 넣는다. 실행 중에는 내려받지 않는다.
RUN java -cp app.jar -Dloader.main=com.microsoft.playwright.CLI \
        org.springframework.boot.loader.launch.PropertiesLauncher install --with-deps chromium \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --create-home briefly \
    && mkdir -p /app/data && chown briefly /app/data
ENV PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1
USER briefly
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
