package com.sharkfin.bodymagic.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sharkfin.bodymagic.Swap;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

/** タイトル画面で新しいバージョンを知らせて、ダウンロードする */
public final class Updater {
    private static final Logger LOG = LoggerFactory.getLogger("bodymagic-update");
    private static final String REPO = "sharkfin13/blood-magic-mod";
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases/tags/neoforge";
    private static final String FILES = "https://github.com/" + REPO + "/releases/download/";
    private static final Pattern JAR = Pattern.compile("bodymagic-neoforge-(\\d+\\.\\d+\\.\\d+)\\.jar");

    record Release(String version, String name, String url, String digest) {
    }

    private static volatile Release found;
    private static volatile boolean checked;
    private static boolean shown;

    public static void register() {
        String current = ModList.get().getModContainerById("bodymagic").orElseThrow().getModInfo().getVersion().toString();
        start(() -> check(current));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            Minecraft client = Minecraft.getInstance();
            if (shown || !checked || !(client.screen instanceof TitleScreen)) return;
            shown = true;
            boolean wom = WomInstall.wanted();
            if (found != null || wom) client.setScreen(new UpdateScreen(client.screen, current, found, wom));
        });
    }

    static void start(Runnable task) {
        Thread thread = new Thread(task, "bodymagic-update");
        thread.setDaemon(true);
        thread.start();
    }

    static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "bodymagic-updater");
        if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
        return c;
    }

    private static void check(String current) {
        try (InputStream in = open(API).getInputStream()) {
            JsonObject release = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            Release best = null;
            for (JsonElement element : release.getAsJsonArray("assets")) {
                JsonObject asset = element.getAsJsonObject();
                String name = asset.get("name").getAsString();
                Matcher m = JAR.matcher(name);
                String url = asset.get("browser_download_url").getAsString();
                if (!m.matches() || !url.startsWith(FILES)) continue;
                JsonElement digest = asset.get("digest");
                if (newer(m.group(1), best == null ? current : best.version())) {
                    best = new Release(m.group(1), name, url, digest == null || digest.isJsonNull() ? null : digest.getAsString());
                }
            }
            found = best;
        } catch (Exception e) {
            // つながらない時は何もしないで普通に遊べるようにする
            LOG.info("更新を確認できませんでした: {}", e.toString());
        } finally {
            checked = true;
        }
    }

    static boolean newer(String a, String b) {
        String[] x = a.split("\\.");
        String[] y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int l = i < x.length ? Integer.parseInt(x[i]) : 0;
            int r = i < y.length ? Integer.parseInt(y[i]) : 0;
            if (l != r) return l > r;
        }
        return false;
    }

    /** ダウンロードして、ゲームが閉じたら入れ替わるようにする */
    static void install(Release release) throws Exception {
        Path old = ModList.get().getModFileById("bodymagic").getFile().getFilePath().toAbsolutePath();
        if (!Files.isRegularFile(old) || !old.toString().endsWith(".jar")) throw new IOException("jarから起動していません");
        // .jarで終わらない名前なら、入れ替える前に読み込まれることはない
        Path download = old.resolveSibling(release.name() + ".download");
        try (InputStream in = open(release.url()).getInputStream()) {
            Files.copy(in, download, StandardCopyOption.REPLACE_EXISTING);
        }
        verify(download, release.digest());
        Path helper = Files.createTempFile("bodymagic-updater", ".jar");
        Files.copy(download, helper, StandardCopyOption.REPLACE_EXISTING);
        String java = ProcessHandle.current().info().command()
                .orElse(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        new ProcessBuilder(java, "-cp", helper.toString(), Swap.class.getName(),
                String.valueOf(ProcessHandle.current().pid()), old.toString(), download.toString(),
                old.resolveSibling(release.name()).toString())
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
    }

    /** 途中で切れたファイルを入れないように確かめる */
    private static void verify(Path file, String digest) throws Exception {
        if (digest != null && digest.startsWith("sha256:")) {
            String actual = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
            if (!actual.equalsIgnoreCase(digest.substring(7))) {
                Files.delete(file);
                throw new IOException("ファイルが壊れています");
            }
        }
        try (ZipFile zip = new ZipFile(file.toFile())) {
            if (zip.getEntry("META-INF/neoforge.mods.toml") == null) throw new IOException("MODのファイルではありません");
        }
    }
}
