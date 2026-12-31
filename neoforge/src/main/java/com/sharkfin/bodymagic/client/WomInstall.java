package com.sharkfin.bodymagic.client;

import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.stream.Stream;

/** Weapons of Miracles を公式の配布元(Modrinth)から直接 mods に入れる。このMODには中身を含めない */
final class WomInstall {
    static final String NAME = "WeaponsOfMiracles-2.0.178.jar";
    private static final String URL = "https://cdn.modrinth.com/data/oWx9p4ug/versions/9A6sb3T8/" + NAME;
    private static final String SHA512 = "b4536d5b86a7f7f7a378520be523d636819112fbf0578894b3dc9fbf99cb8d17698ccd91facbbb660991d6147fe98ef6b465721dcac5d764c60d03f8b9d4384a";

    private static Path declined() {
        return FMLPaths.CONFIGDIR.get().resolve("bodymagic-no-wom.txt");
    }

    /** このMODが入っている mods フォルダ。jarから起動していない時は null */
    private static Path mods() {
        Path jar = ModList.get().getModFileById("bodymagic").getFile().getFilePath().toAbsolutePath();
        return Files.isRegularFile(jar) && jar.toString().endsWith(".jar") ? jar.getParent() : null;
    }

    /** まだ入っていなくて、「いらない」も押されていない */
    static boolean wanted() {
        Path mods = mods();
        if (mods == null || ModList.get().isLoaded("wom") || Files.exists(declined())) return false;
        try (Stream<Path> files = Files.list(mods)) {
            // 別の版や止めてあるファイルがある時は、二重に入れない
            return files.noneMatch(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).startsWith("weaponsofmiracles"));
        } catch (IOException e) {
            return false;
        }
    }

    static void decline() {
        try {
            Files.writeString(declined(), "このファイルを消すと、Weapons of Miracles を入れるかもう一度聞きます\n");
        } catch (IOException ignored) {
        }
    }

    static void install() throws Exception {
        download(mods());
    }

    static void download(Path dir) throws Exception {
        Path part = dir.resolve(NAME + ".download");
        try (InputStream in = Updater.open(URL).getInputStream()) {
            Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
        }
        String actual = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-512").digest(Files.readAllBytes(part)));
        if (!actual.equals(SHA512)) {
            Files.delete(part);
            throw new IOException("ファイルが壊れています");
        }
        Files.move(part, dir.resolve(NAME), StandardCopyOption.REPLACE_EXISTING);
    }
}
