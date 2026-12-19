ARG RUNTIME_IMAGE=eclipse-temurin:21-jdk-ubi10-minimal

FROM ${RUNTIME_IMAGE} AS runner

WORKDIR /app

# CI(Maven)에서 빌드된 target 디렉토리 안의 jar 파일을 복사하여 사용
COPY target/allstudy-api.jar /app/allstudy-api.jar

# 비 root 사용자 / 그룹 생성 (UBI minimal에 useradd가 없으면 설치)
RUN (command -v useradd > /dev/null || microdnf install -y shadow-utils) \
   && groupadd -r -g 1001 system \
   && useradd -r -u 1001 -g system -m itleader

# 애플리케이션 디렉토리 권한 조정
RUN chown -R itleader:system /app

# 비 root 계정으로 실행
USER itleader

# 실제 외부 노출 포트는 K8S Service/Ingress에서 제어
EXPOSE 8090

ENV JAVA_OPTS=""

CMD ["sh", "-c", "java $JAVA_OPTS -jar /app/allstudy-api.jar"]