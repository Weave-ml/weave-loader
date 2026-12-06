package org.weavemc.metadata;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModResolverTest {
    private static final Platform PLATFORM = Platform.of("1.21.1", "0.1.0", "0.16.14", "21.1.268");

    private static ModInfo mod(ModEcosystem ecosystem, String id, String version, ModEnvironment env,
                               Dependency... dependencies) {
        ModInfo.Builder builder = ModInfo.builder(ecosystem, id)
                .version(version)
                .environment(env)
                .source(Path.of(id + ".jar"));
        for (Dependency dependency : dependencies) {
            builder.dependency(dependency);
        }
        return builder.build();
    }

    @Test
    void missingFabricApiIsAnErrorWithHint() {
        ModInfo sodium = mod(ModEcosystem.FABRIC, "sodium", "0.5.11", ModEnvironment.CLIENT,
                new Dependency("fabric-api", "*", DependencyKind.REQUIRED, ModEcosystem.FABRIC));

        ResolutionReport report = ModResolver.resolve(List.of(sodium), true, PLATFORM);

        assertTrue(report.hasErrors());
        ResolutionIssue issue = report.issues(Severity.ERROR).getFirst();
        assertEquals("missing_dependency", issue.code());
        assertTrue(issue.message().contains("Fabric API"));
    }

    @Test
    void platformDependenciesSatisfyMixedPacks() {
        ModInfo neo = mod(ModEcosystem.NEOFORGE, "examplemod", "1.0.0", ModEnvironment.UNIVERSAL,
                new Dependency("neoforge", "[21.1,22)", DependencyKind.REQUIRED, ModEcosystem.NEOFORGE));
        ModInfo fabric = mod(ModEcosystem.FABRIC, "lithium", "0.14.0", ModEnvironment.UNIVERSAL,
                new Dependency("fabricloader", ">=0.15.0", DependencyKind.REQUIRED, ModEcosystem.FABRIC),
                new Dependency("minecraft", "1.21.x", DependencyKind.REQUIRED, ModEcosystem.FABRIC));

        ResolutionReport report = ModResolver.resolve(List.of(neo, fabric), true, PLATFORM);

        assertFalse(report.hasErrors(), () -> report.issues().toString());
        assertEquals(2, report.mods().size());
        assertEquals(1L, report.ecosystemCounts().get(ModEcosystem.FABRIC));
    }

    @Test
    void duplicateModIdIsReported() {
        ModInfo fabricJar = mod(ModEcosystem.FABRIC, "JEI", "18.0.0", ModEnvironment.UNIVERSAL);
        ModInfo neoJar = mod(ModEcosystem.NEOFORGE, "jei", "19.0.0", ModEnvironment.UNIVERSAL);

        ResolutionReport report = ModResolver.resolve(List.of(fabricJar, neoJar), true, PLATFORM);

        assertTrue(report.hasErrors());
        assertTrue(report.issues(Severity.ERROR).stream().anyMatch(i -> i.code().equals("duplicate_mod_id")));
    }

    @Test
    void versionMismatchIsReported() {
        ModInfo api = mod(ModEcosystem.FABRIC, "fabric-api", "0.100.0", ModEnvironment.UNIVERSAL);
        ModInfo mod = mod(ModEcosystem.FABRIC, "modmenu", "11.0.0", ModEnvironment.CLIENT,
                new Dependency("fabric-api", ">=0.116.0", DependencyKind.REQUIRED, ModEcosystem.FABRIC));

        ResolutionReport report = ModResolver.resolve(List.of(api, mod), true, PLATFORM);

        ResolutionIssue issue = report.issues(Severity.ERROR).getFirst();
        assertEquals("version_mismatch", issue.code());
        assertTrue(issue.message().contains("0.100.0"));
    }

    @Test
    void serverSkipsClientOnlyMods() {
        ModInfo clientMod = mod(ModEcosystem.FABRIC, "sodium", "0.5.11", ModEnvironment.CLIENT);

        ResolutionReport report = ModResolver.resolve(List.of(clientMod), false, PLATFORM);

        assertTrue(report.mods().isEmpty());
        assertEquals("skipped_side", report.issues(Severity.INFO).getFirst().code());
    }

    @Test
    void underscoreAndHyphenIdsResolveToTheSameMod() {
        ModInfo cloth = mod(ModEcosystem.NEOFORGE, "cloth_config", "15.0.140", ModEnvironment.UNIVERSAL);
        ModInfo bomd = mod(ModEcosystem.FABRIC, "bosses_of_mass_destruction", "1.10.2", ModEnvironment.UNIVERSAL,
                new Dependency("cloth-config", ">=15.0.0", DependencyKind.REQUIRED, ModEcosystem.FABRIC));

        ResolutionReport report = ModResolver.resolve(List.of(cloth, bomd), true, PLATFORM);

        assertFalse(report.hasErrors(), () -> report.issues().toString());
    }

    @Test
    void unresolvedJarVersionPlaceholderDoesNotFailTheRangeCheck() {
        ModInfo api = mod(ModEcosystem.NEOFORGE, "fabric_api_base", "${file.jarVersion}", ModEnvironment.UNIVERSAL);
        ModInfo cca = mod(ModEcosystem.FABRIC, "cardinal_components_base", "6.1.3", ModEnvironment.UNIVERSAL,
                new Dependency("fabric-api-base", ">=0.1.2", DependencyKind.REQUIRED, ModEcosystem.FABRIC));

        ResolutionReport report = ModResolver.resolve(List.of(api, cca), true, PLATFORM);

        assertFalse(report.hasErrors(), () -> report.issues().toString());
    }

    @Test
    void declaredIncompatibilityIsReported() {
        ModInfo target = mod(ModEcosystem.FABRIC, "oldlib", "1.4.0", ModEnvironment.UNIVERSAL);
        ModInfo mod = mod(ModEcosystem.NEOFORGE, "newmod", "2.0.0", ModEnvironment.UNIVERSAL,
                new Dependency("oldlib", "[1.0,2.0)", DependencyKind.BREAKS, ModEcosystem.NEOFORGE));

        ResolutionReport report = ModResolver.resolve(List.of(target, mod), true, PLATFORM);

        assertTrue(report.hasErrors());
        assertEquals("declared_incompatibility", report.issues(Severity.ERROR).getFirst().code());
    }
}
