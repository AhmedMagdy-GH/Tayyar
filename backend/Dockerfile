# syntax=docker/dockerfile:1.7

FROM maven:3.10.3-eclipse-temurin-21-noble@sha256:aa1cc4a7f9abcf002b9637639a0403c52b2236f62f27ee7b23283f9e60a88adb AS builder
RUN apt-get update && \
    apt-get install -y --no-install-recommends login passwd && \
    dpkg --compare-versions "$(dpkg-query -W -f='${Version}' login)" ge '1:4.13+dfsg1-4ubuntu3.4' && \
    dpkg --compare-versions "$(dpkg-query -W -f='${Version}' passwd)" ge '1:4.13+dfsg1-4ubuntu3.4' && \
    rm -rf /var/lib/apt/lists/*
WORKDIR /workspace

COPY pom.xml ./
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -Dmaven.test.skip=true dependency:go-offline

COPY src/main/ src/main/
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -Dmaven.test.skip=true clean package && \
    cp target/backend-*.jar /workspace/app.jar

COPY docker/HealthProbe.java /workspace/health-probe/HealthProbe.java
RUN javac -d /workspace/health-probe /workspace/health-probe/HealthProbe.java && \
    rm /workspace/health-probe/HealthProbe.java

FROM eclipse-temurin:21-jre-jammy@sha256:c49679030e6d840bd2ec87f6f0fe4bef44f788db4b80128c2b09f71563aa1a7f AS runtime

RUN groupadd --gid 10001 tayyar && \
    useradd --uid 10001 --gid tayyar --no-create-home --home-dir /nonexistent \
        --shell /usr/sbin/nologin tayyar && \
    install -d -o root -g tayyar -m 0750 /opt/tayyar /opt/tayyar/health-probe

WORKDIR /opt/tayyar
COPY --from=builder --chown=root:tayyar --chmod=0440 /workspace/app.jar ./app.jar
COPY --from=builder --chown=root:tayyar --chmod=0440 /workspace/health-probe/HealthProbe.class \
    ./health-probe/HealthProbe.class

ADD --checksum=sha256:90a6f1a7978a1b1b096dca6c57511ca48d3b8cf052f8e704baf358f34ea2f21b --chown=root:tayyar --chmod=0444 https://truststore.pki.rds.amazonaws.com/global/global-bundle.pem /opt/tayyar/rds-global-bundle.pem

VOLUME ["/tmp"]
ENV SPRING_PROFILES_ACTIVE=production
EXPOSE 8080
USER 10001:10001

ENTRYPOINT ["java", "-jar", "/opt/tayyar/app.jar"]
