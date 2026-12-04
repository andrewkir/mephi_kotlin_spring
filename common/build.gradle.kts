plugins { `java-library` }
dependencies {
    api("org.springframework.boot:spring-boot-starter-aop")
    api("org.springframework:spring-jdbc")
    api("io.swagger.core.v3:swagger-models-jakarta:2.2.30")
    api("org.springframework:spring-tx")
    api("org.springframework.boot:spring-boot-starter-web")
    api("org.springframework.boot:spring-boot-starter-security")
    api("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    api("org.springframework.boot:spring-boot-starter-validation")
    api("com.fasterxml.jackson.module:jackson-module-kotlin")
}
