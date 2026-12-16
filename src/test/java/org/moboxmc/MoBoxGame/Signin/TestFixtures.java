package org.moboxmc.MoBoxGame.Signin;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.moboxmc.MoBoxGame.Signin.Config.ConfigException;
import org.moboxmc.MoBoxGame.Signin.Config.ConfigLoader;
import org.moboxmc.MoBoxGame.Signin.Config.SigninSettings;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 单元测试公共资源读取与临时文件工具。
 */
public final class TestFixtures {
    private TestFixtures() {
    }

    public static String resourceText(String path) throws IOException {
        InputStream input = TestFixtures.class.getClassLoader().getResourceAsStream(path);
        if (input == null) {
            throw new IOException("找不到测试资源：" + path);
        }
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer,0,read);
            }
            return new String(output.toByteArray(),StandardCharsets.UTF_8);
        } finally {
            input.close();
        }
    }

    public static YamlConfiguration yaml(String text) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
            return yaml;
        } catch (InvalidConfigurationException e) {
            throw new ConfigException("测试 YAML 解析失败",e);
        }
    }

    public static YamlConfiguration defaultConfigYaml() throws IOException {
        return yaml(resourceText("moboxgame/signin/config.yml"));
    }

    public static SigninSettings defaultSettings() throws IOException {
        return ConfigLoader.loadSettings(defaultConfigYaml());
    }

    public static SigninSettings settingsWith(String oldText,String newText) throws IOException {
        String text = resourceText("moboxgame/signin/config.yml");
        if (!text.contains(oldText)) {
            throw new IllegalArgumentException("配置模板中找不到替换目标：" + oldText);
        }
        return ConfigLoader.loadSettings(yaml(text.replace(oldText,newText)));
    }

    public static Path writeTempFile(String prefix,String text) throws IOException {
        Path file = Files.createTempFile(prefix,".yml");
        Files.write(file,text.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    public static void deleteRecursively(Path path) {
        if (path == null) {
            return;
        }
        File file = path.toFile();
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (int i = 0; i < children.length; i++) {
                    deleteRecursively(children[i].toPath());
                }
            }
        }
        if (file.exists() && !file.delete()) {
            file.deleteOnExit();
        }
    }
}