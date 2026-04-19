# PaymentService Agent Guidelines

## Architecture Overview
This is a Spring Boot 3.5.13 microservice for payment processing in an eCommerce platform. It follows standard Spring Boot conventions with REST APIs, JPA data persistence, and Kafka messaging.

- **Main Entry Point**: `PaymentServiceApplication.java` - standard Spring Boot app with `@SpringBootApplication`
- **Configuration**: Minimal `application.properties` with app name "PaymentService"
- **Package Structure**: `com.ecommerce.PaymentService` - all components under this package

## Dependencies & Integrations
- **Database**: MySQL via `mysql-connector-j` (runtime scope)
- **Messaging**: Apache Kafka via `spring-kafka` for event-driven communication
- **Web**: Spring Web for REST endpoints
- **Data**: Spring Data JPA for ORM
- **Validation**: Bean validation for input validation
- **Utilities**: Lombok for boilerplate reduction (configured in Maven with annotation processors)

## Build & Development Workflow
- **Build Tool**: Maven with `pom.xml` inheriting from Spring Boot parent
- **Java Version**: 17
- **Run Locally**: `mvn spring-boot:run` or `./mvnw spring-boot:run`
- **Build JAR**: `mvn clean package` (excludes Lombok from fat JAR)
- **Test**: `mvn test` (includes Kafka test support)
- **Lombok Processing**: Configured in `maven-compiler-plugin` for both compile and test-compile phases

## Code Patterns
- **Annotations**: Use Lombok's `@Data`, `@AllArgsConstructor`, etc. for entities and DTOs
- **Entities**: JPA entities in subpackages under `com.ecommerce.PaymentService`
- **Controllers**: REST controllers with Spring Web annotations
- **Services**: Business logic in service classes
- **Kafka**: Producers/consumers for payment events (e.g., payment initiated, processed)

## Key Files
- `pom.xml`: Dependency management and build configuration
- `src/main/resources/application.properties`: Basic config (extend with DB/Kafka URLs via env vars)
- `HELP.md`: Spring Boot reference docs

## Conventions
- Empty overrides in `pom.xml` for license/developers to prevent inheritance from parent
- Test classes use JUnit 5 with `@SpringBootTest` for integration tests</content>
<parameter name="filePath">E:\projects\eCommercePlatform\PaymentService\AGENTS.md
