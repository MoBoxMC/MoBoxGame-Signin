package org.moboxmc.MoBoxGame.Signin;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertTrue;

public class BuildConfigurationTest {

    @Test
    public void pomTargetsJavaEightWhileBuildingWithJdkSeventeenOrNewer() throws Exception {
        String pom = read("pom.xml");
        assertTrue(pom.contains("<release>8</release>"));
        assertTrue(pom.contains("26.3-R0.1-SNAPSHOT"));
        assertTrue(pom.contains("sqlite-jdbc"));
        assertTrue(pom.contains("maven-dependency-plugin"));
        assertTrue(pom.contains("MoBoxGame-Lib-Spigot"));
        assertTrue(pom.contains("MoBoxGame-Menu"));
        assertTrue(pom.contains("<scope>provided</scope>"));
        assertTrue(pom.contains("<version>[17,)</version>"));
    }

    @Test
    public void workflowsBuildOnJdk17And21AndReleaseTaggedArtifacts() throws Exception {
        String build = read(".github/workflows/build.yml");
        assertTrue(build.contains("['17', '21']"));
        assertTrue(build.contains("clean verify"));
        assertTrue(build.contains("verify-jar.sh"));
        assertTrue(build.contains("MoBoxGame-Lib"));
        assertTrue(build.contains("MoBoxGame-Menu"));
        assertTrue(build.contains("dependencies/MoBoxGame-Menu/pom.xml install"));
        String release = read(".github/workflows/release.yml");
        assertTrue(release.contains("'v*'"));
        assertTrue(release.contains("SHA256SUMS.txt"));
        assertTrue(release.contains("MoBoxGame-Signin.jar"));
    }

    @Test
    public void jarVerificationChecksResourcesDependenciesAndBytecode() throws Exception {
        String script = read("scripts/verify-jar.sh");
        assertTrue(script.contains("moboxgame/signin/lib/sqlite-jdbc-3.34.0.jar"));
        assertTrue(script.contains("^org/sqlite/"));
        assertTrue(script.contains("^org/bukkit/"));
        assertTrue(script.contains("^org/moboxmc/MoBoxGame/Menu/"));
        assertTrue(script.contains("major version"));
        assertTrue(script.contains("embedded SQLite classes"));
        assertTrue(!Files.exists(Paths.get("src/main/java/org/moboxmc/MoBoxGame/Signin/Menu/SigninMenuHolder.java")));
        assertTrue(!Files.exists(Paths.get("src/main/java/org/moboxmc/MoBoxGame/Signin/Listener/SigninMenuListener.java")));
    }

    private static String read(String relative) throws Exception {
        Path path = Paths.get(relative);
        return new String(Files.readAllBytes(path),StandardCharsets.UTF_8);
    }
}