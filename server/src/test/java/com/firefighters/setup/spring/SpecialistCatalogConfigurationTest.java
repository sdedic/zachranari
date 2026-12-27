package com.firefighters.setup.spring;

import com.firefighters.setup.Specialist;
import com.firefighters.setup.SpecialistCatalog;
import com.firefighters.setup.spring.SetupConfiguration.SpecialistProperties;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SpecialistCatalogConfigurationTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
        .withInitializer(new ConfigDataApplicationContextInitializer())
        .withUserConfiguration(SetupConfiguration.class);

    @Test
    void loadsAllEightGameplaySpecialistsAndFindsEachById() {
        context.run(app -> {
            assertThat(app).hasNotFailed();
            var catalog = app.getBean(SpecialistCatalog.class);
            assertThat(catalog.all().stream()
                    .map(Specialist::id).toList())
                    .containsExactlyInAnyOrder(
                            "commander",
                            "driver",
                            "foam",
                            "generalist",
                            "hazmat",
                            "medic",
                            "rescue",
                            "thermal"
                    );
            for (var specialist : catalog.all()) {
                assertThat(catalog.get(specialist.id())).isSameAs(specialist);
            }
            assertThatThrownBy(() -> catalog.all().clear()).isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void rejectsMissingAndUnknownSpecialistIds() {
        context.run(app -> {
            var catalog = app.getBean(SpecialistCatalog.class);
            for (String id : new String[]{null, "", "  "}) {
                assertThatThrownBy(() -> catalog.get(id)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Specialist ID is required");
            }
            for (String id : List.of("unknown", "Medic")) {
                assertThatThrownBy(() -> catalog.get(id)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Unknown specialist: " + id);
            }
        });
    }

    @Test
    void appliesExternalConfigurationIncludingExplicitZeroCosts() {
        context.withPropertyValues(
            "firefighters.gameplay.specialists.generalist.general-ap=6",
            "firefighters.gameplay.specialists.commander.bonus-ap=1",
            "firefighters.gameplay.specialists.medic.extinguishing-multiplier=3",
            "firefighters.gameplay.specialists.rescue.demolition-ap=0",
            "firefighters.gameplay.specialists.driver.cannon-ap=0"
        ).run(app -> {
            assertThat(app).hasNotFailed();
            var catalog = app.getBean(SpecialistCatalog.class);
            assertThat(catalog.get("generalist").generalAp()).isEqualTo(6);
            assertThat(catalog.get("commander").bonusAp()).isEqualTo(1);
            assertThat(catalog.get("medic").extinguishingMultiplier()).isEqualTo(3);
            assertThat(catalog.get("rescue").demolitionAp()).isZero();
            assertThat(catalog.get("driver").cannonAp()).isZero();
            assertThat(catalog.get("driver").demolitionAp()).isNull();
            assertThat(catalog.get("thermal").generalAp()).isEqualTo(4);
        });
    }

    @Test
    void suppliesNeutralDefaultsForOmittedOptionalParameters() {
        context.withPropertyValues("firefighters.gameplay.specialists.custom.general-ap=4").run(app -> {
            assertThat(app).hasNotFailed();
            var catalog = app.getBean(SpecialistCatalog.class);
            assertThat(catalog.get("custom")).isEqualTo(new Specialist("custom", 4, 0, 1, null, null));
            assertThat(catalog.all()).hasSize(9);
        });
    }

    @Test
    void loadsProfileSpecificSpecialistOverrides() {
        context.withPropertyValues("spring.profiles.active=preset").run(app -> {
            assertThat(app).hasNotFailed();
            var catalog = app.getBean(SpecialistCatalog.class);
            assertThat(catalog.get("driver").cannonAp()).isEqualTo(1);
            assertThat(catalog.get("driver").generalAp()).isEqualTo(4);
            assertThat(catalog.get("rescue").demolitionAp()).isEqualTo(1);
            assertThat(catalog.all()).hasSize(8);
        });
    }

    @Test
    void rejectsInvalidMetadataAtStartup() {
        for (String property : List.of(
                "firefighters.gameplay.specialists.medic.general-ap=0",
                "firefighters.gameplay.specialists.medic.bonus-ap=-1",
                "firefighters.gameplay.specialists.medic.extinguishing-multiplier=0",
                "firefighters.gameplay.specialists.medic.demolition-ap=-1",
                "firefighters.gameplay.specialists.medic.cannon-ap=-1")) {
            context.withPropertyValues(property).run(app -> {
                assertThat(app).hasFailed();
                assertThat(app.getStartupFailure()).hasRootCauseMessage("Invalid specialist metadata: medic");
            });
        }
    }

    @Test
    void requiresAnExplicitSpecialistCatalog() {
        for (var properties : List.of(new SpecialistProperties(null), new SpecialistProperties(Map.of()))) {
            assertThatThrownBy(() -> new SetupConfiguration().specialistCatalog(properties))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("At least one specialist must be configured");
        }
    }

    @Test
    void snapshotsConfigurationInsteadOfExposingItsMutableMap() {
        context.run(app -> {
            var catalog = app.getBean(SpecialistCatalog.class);
            var properties = app.getBean(SpecialistProperties.class);
            properties.specialists().clear();
            assertThat(catalog.get("generalist").generalAp()).isEqualTo(5);
            assertThat(catalog.all()).hasSize(8);
        });
    }

    @Test
    void metadataSerializesWithoutLocalizedProseOrBehaviorDeclarations() {
        context.run(app -> {
            var catalog = app.getBean(SpecialistCatalog.class);
            var json = JsonMapper.builder().build();
            var encoded = json.readTree(json.writeValueAsString(catalog.get("rescue")));
            assertThat(encoded.size()).isEqualTo(6);
            assertThat(encoded.path("id").asText()).isEqualTo("rescue");
            assertThat(encoded.path("generalAp").asInt()).isEqualTo(4);
            assertThat(encoded.path("bonusAp").asInt()).isEqualTo(3);
            assertThat(encoded.path("extinguishingMultiplier").asInt()).isEqualTo(2);
            assertThat(encoded.path("demolitionAp").asInt()).isEqualTo(1);
            assertThat(encoded.path("cannonAp").isNull()).isTrue();
            assertThat(encoded.has("name")).isFalse();
            assertThat(encoded.has("description")).isFalse();
        });
    }
}
