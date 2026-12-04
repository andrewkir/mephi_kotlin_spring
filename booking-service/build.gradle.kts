plugins {
    id("org.springframework.boot")
    kotlin("plugin.jpa")
    kotlin("plugin.allopen")
}
dependencies {
    testImplementation(project(":hotel-service"))
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.4.0")
    implementation(project(":common"))
    runtimeOnly("com.h2database:h2")
    testImplementation("org.springframework.security:spring-security-test")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.cloud:spring-cloud-starter-netflix-eureka-client")
    implementation("org.springframework.cloud:spring-cloud-starter-loadbalancer")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.9")
    implementation("io.github.resilience4j:resilience4j-circuitbreaker:2.3.0")
}

allOpen {
    annotation("jakarta.persistence.Entity")
    annotation("jakarta.persistence.MappedSuperclass")
    annotation("jakarta.persistence.Embeddable")
}
