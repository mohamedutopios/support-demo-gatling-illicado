FROM openjdk:11-jdk-slim

# Variables de version Gatling
ENV GATLING_VERSION=3.9.5
ENV GATLING_HOME=/opt/gatling

# Installer dépendances, télécharger et extraire Gatling
RUN apt-get update && apt-get install -y wget unzip bash && \
    wget -q https://repo1.maven.org/maven2/io/gatling/highcharts/gatling-charts-highcharts-bundle/${GATLING_VERSION}/gatling-charts-highcharts-bundle-${GATLING_VERSION}-bundle.zip && \
    unzip gatling-charts-highcharts-bundle-${GATLING_VERSION}-bundle.zip -d /opt && \
    mv /opt/gatling-charts-highcharts-bundle-${GATLING_VERSION} ${GATLING_HOME} && \
    rm gatling-charts-highcharts-bundle-${GATLING_VERSION}-bundle.zip && \
    apt-get clean && rm -rf /var/lib/apt/lists/*

WORKDIR ${GATLING_HOME}

# Dossier simulations et résultats seront montés par docker-compose
VOLUME ["${GATLING_HOME}/user-files/simulations", "${GATLING_HOME}/results"]

# Point d’entrée : bash interactif pour lancer des scénarios manuellement
ENTRYPOINT ["/bin/bash"]
