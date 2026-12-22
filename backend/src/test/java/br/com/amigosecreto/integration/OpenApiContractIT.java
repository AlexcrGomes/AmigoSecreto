package br.com.amigosecreto.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.JsonNode;

/**
 * A API implementada e os contratos (contracts/openapi.yaml das features 001 a 004, 006 e 007) batem. Os contratos da 002
 * em diante listam só o que é novo ou mudou; as rotas valem pela união dos arquivos (research R24 da 002).
 *
 *
 * <p>Roda no perfil {@code dev}, o único em que o springdoc gera a documentação.
 */
@ActiveProfiles({"test", "dev"})
class OpenApiContractIT extends AbstractIntegrationTest {

    private static final Path CONTRACT_001 = Path.of("../specs/001-amigo-secreto-sorteio/contracts/openapi.yaml");
    private static final Path CONTRACT_002 = Path.of("../specs/002-grupo-evento-confirmacao/contracts/openapi.yaml");
    private static final Path CONTRACT_003 = Path.of("../specs/003-lista-desejos/contracts/openapi.yaml");
    private static final Path CONTRACT_004 = Path.of("../specs/004-participantes-dependentes/contracts/openapi.yaml");
    private static final Path CONTRACT_006 = Path.of("../specs/006-recuperacao-senha/contracts/openapi.yaml");
    private static final Path CONTRACT_007 = Path.of("../specs/007-notificacoes-status/contracts/openapi.yaml");
    private static final Set<String> HTTP_METHODS = Set.of("get", "post", "put", "patch", "delete");

    @Test
    void implementedRoutesMatchTheContracts() throws IOException {
        for (Path contract :
                List.of(CONTRACT_001, CONTRACT_002, CONTRACT_003, CONTRACT_004, CONTRACT_006, CONTRACT_007)) {
            assertThat(contract)
                    .as("o teste roda a partir de backend/ com o repositório completo")
                    .exists();
        }

        Set<String> generated = generatedRoutes();
        Set<String> documented = new TreeSet<>(contractRoutes(CONTRACT_001));
        documented.addAll(contractRoutes(CONTRACT_002));
        documented.addAll(contractRoutes(CONTRACT_003));
        documented.addAll(contractRoutes(CONTRACT_004));
        documented.addAll(contractRoutes(CONTRACT_006));
        // As rotas de aparelho chegam com a US2 da 007 (tarefa T027, que remove esta exceção)
        contractRoutes(CONTRACT_007).stream()
                .filter(route -> !route.contains("/notifications/devices"))
                .forEach(documented::add);

        assertThat(generated)
                .as("as rotas implementadas são exatamente as dos contratos 001 + 002 + 003 + 004 + 006 + 007")
                .isEqualTo(documented);
    }

    @Test
    void apiDocsRequireLoginEvenInDev() {
        assertThat(newClient().get("/v3/api-docs").status()).isEqualTo(401);
    }

    private Set<String> generatedRoutes() {
        ApiClient client = newClient();
        client.register("Doc", "doc." + UUID.randomUUID() + "@ex.com", "senha-forte");
        ApiClient.Response docs = client.get("/v3/api-docs");
        assertThat(docs.status()).isEqualTo(200);

        Set<String> generated = new TreeSet<>();
        JsonNode paths = docs.json().get("paths");
        for (String path : paths.propertyNames()) {
            for (String method : paths.get(path).propertyNames()) {
                if (HTTP_METHODS.contains(method)) {
                    generated.add(method.toUpperCase() + " " + path);
                }
            }
        }
        return generated;
    }

    @SuppressWarnings("unchecked")
    private static Set<String> contractRoutes(Path file) throws IOException {
        Map<String, Object> contract;
        try (InputStream in = Files.newInputStream(file)) {
            contract = new Yaml().load(in);
        }
        Set<String> routes = new TreeSet<>();
        Map<String, Map<String, Object>> paths = (Map<String, Map<String, Object>>) contract.get("paths");
        paths.forEach((path, operations) -> operations.keySet().stream()
                .filter(HTTP_METHODS::contains)
                .forEach(method -> routes.add(method.toUpperCase() + " /api/v1" + path)));
        return routes;
    }
}
