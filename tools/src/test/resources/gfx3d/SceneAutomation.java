import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import kotlin.Unit;
import pkmn.desktop.Automation;
import pkmn.desktop.DesktopPlatform;
import pkmn.game.NoAudio;
import pkmn.game.PkmnGame;
import pkmn.game.gfx3d.SceneBenchKt;
import pkmn.game.overworld.OverworldScreen;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Test-only desktop entry point, run in JDK source-file mode against :desktop:installDist.
 * Handle the leading scenebench command on the GL thread, then hand the script to the game's
 * regular Automation (including perf). The fixture only exists on this test classpath.
 */
class SceneAutomation {
    public static void main(String[] args) throws Exception {
        var lines = Files.readAllLines(Path.of(args[0]));
        var command = List.of(lines.remove(0).strip().split("\\s+"));
        if (!command.get(0).equals("scenebench")) throw new IllegalArgumentException("Expected scenebench [map ...]");
        var output = Files.createDirectories(Path.of(args[1]));
        var saves = Files.createTempDirectory(output, "saves-");
        var game = new PkmnGame(new DesktopPlatform(saves.toFile(), false), () -> NoAudio.INSTANCE);
        game.setQuickstart("ARI");
        game.setFixedStep(1f / 60);
        game.setFrameHook(g -> {
            if (g.top() instanceof OverworldScreen) {
                SceneBenchKt.sceneBench(g, command.subList(1, command.size()));
                new Automation(lines, output.toFile()).attach(g);
            }
            return Unit.INSTANCE;
        });
        var config = new Lwjgl3ApplicationConfiguration();
        config.setWindowedMode(256, 224);
        config.setForegroundFPS(60);
        config.useVsync(true);
        config.setIdleFPS(60);
        new Lwjgl3Application(game, config);
    }
}
