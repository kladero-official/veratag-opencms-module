# Builds the two compiled parts of the module from this repository: the admin UI and the Java library.
# Run it through `npm run zip:release`, which passes the pinned images from image-lock.json.
ARG NODE_IMAGE
ARG OPENCMS_IMAGE
ARG MAVEN_IMAGE

FROM ${NODE_IMAGE} AS ui
WORKDIR /build
COPY package.json package-lock.json ./
RUN npm ci
COPY assets assets
COPY src/ui/admin src/ui/admin
RUN VERATAG_BUILD_MODE=production npm run build:ui

# The OpenCms and servlet libraries the module is compiled against come from the official OpenCms image.
FROM ${OPENCMS_IMAGE} AS host
RUN mkdir -p /host-jars /tmp/war && cd /tmp/war && jar xf /artifacts/opencms.war WEB-INF/lib \
 && cp WEB-INF/lib/opencms.jar /host-jars/opencms.jar \
 && cp WEB-INF/lib/jakarta.servlet-api-6.*.jar /host-jars/servlet-api.jar \
 && cp WEB-INF/lib/vaadin-server-*-jakartaee.jar /host-jars/vaadin-server.jar \
 && cp WEB-INF/lib/vaadin-shared-8*.jar /host-jars/vaadin-shared.jar \
 && cp WEB-INF/lib/quartz-2*.jar /host-jars/quartz.jar

FROM ${MAVEN_IMAGE} AS java
ARG VERSION
COPY --from=host /host-jars/ /host-jars/
RUN cd /tmp && for artifact in opencms servlet-api vaadin-server vaadin-shared quartz; do \
      mvn -B org.apache.maven.plugins:maven-install-plugin:3.1.4:install-file -Dfile="/host-jars/$artifact.jar" \
        -DgroupId=local.opencms.jakarta -DartifactId="$artifact" -Dversion=22.0 -Dpackaging=jar -DgeneratePom=true || exit 1; \
    done
WORKDIR /build
COPY pom.xml ./
COPY config config
COPY src/java src/java
COPY src/generated src/generated
COPY src/resources src/resources
RUN mvn -B -Drevision="${VERSION}" verify

FROM scratch
COPY --from=ui /build/assets/admin /admin
COPY --from=java /build/target/veratag-module.jar /veratag-module.jar
