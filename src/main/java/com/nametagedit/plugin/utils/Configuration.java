package com.nametagedit.plugin.utils;

import com.google.common.base.Joiner;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

public class Configuration extends YamlConfiguration {

    private final Map<String, List<String>> headers = Maps.newConcurrentMap();
    private final File file;
    private List<String> mainHeader = Lists.newArrayList();
    private boolean loadHeaders;

    public Configuration(File file) {
        this.file = file;
        disableNativeComments();
    }

    /**
     * Spigot 1.18.1+ (including 1.20.4) enables native YAML comment parsing by default.
     * Disable it here so Bukkit's YamlConfiguration comments do not conflict with or
     * duplicate the custom headers managed by this class.
     */
    @SuppressWarnings("deprecation")
    private void disableNativeComments() {
        try {
            options().parseComments(false);
        } catch (NoSuchMethodError ignored) {
            // Spigot < 1.18.1 does not have parseComments
        }
        try {
            options().setHeader(Collections.emptyList());
            options().setFooter(Collections.emptyList());
        } catch (NoSuchMethodError ignored) {
            options().header(null);
        }
    }

    /**
     * Set the main header displayed at top of config.
     *
     * @param header header
     */
    public void mainHeader(String... header) {
        mainHeader = Lists.newArrayList(Arrays.asList(header));
    }

    /**
     * Get main header displayed at top of config.
     *
     * @return header
     */
    public List<String> mainHeader() {
        return mainHeader;
    }

    /**
     * Set option header.
     *
     * @param key    of option (or section)
     * @param header of option (or section)
     */
    public void header(String key, String... header) {
        headers.put(key, Arrays.asList(header));
    }

    /**
     * Get header of option
     *
     * @param key of option (or section)
     * @return Header
     */
    public List<String> header(String key) {
        return headers.get(key);
    }

    public <T> T get(String key, Class<T> type) {
        return type.cast(get(key));
    }

    /**
     * Reload config from file.
     */
    public void reload() {
        reload(headers.isEmpty());
    }

    /**
     * Reload config from file.
     *
     * @param loadHeaders Whether or not to load headers.
     */
    public void reload(boolean loadHeaders) {
        this.loadHeaders = loadHeaders;
        disableNativeComments();
        try {
            load(file);
        } catch (Exception e) {
            Bukkit.getLogger().log(Level.WARNING, "failed to reload file", e);
        }
    }

    @Override
    public void loadFromString(String contents) throws InvalidConfigurationException {
        disableNativeComments();
        String normalized = contents.replace("\r\n", "\n").replace("\r", "\n");
        if (!loadHeaders) {
            super.loadFromString(normalized);
            disableNativeComments();
            return;
        }

        this.headers.clear();
        this.mainHeader.clear();

        StringBuilder memoryData = new StringBuilder();

        // Parse headers
        final int indentLength = Math.max(1, options().indent());
        final String pathSeparator = Character.toString(options().pathSeparator());
        List<String> keyPath = new ArrayList<>();
        List<String> pendingHeaders = Lists.newArrayList();
        for (String line : normalized.split("\n")) {
            if (line.trim().isEmpty()) continue; // Skip empty lines
            int indent = getSuccessiveCharCount(line, ' ');
            String subline = indent > 0 ? line.substring(indent) : line;
            if (subline.startsWith("#")) {
                if (subline.startsWith("#>")) {
                    String txt = subline.startsWith("#> ") ? subline.substring(3) : subline.substring(2);
                    mainHeader.add(txt);
                    continue;
                }

                // Add header to list
                String txt = subline.startsWith("# ") ? subline.substring(2) : subline.substring(1);
                pendingHeaders.add(txt);
                continue;
            }

            int colonIndex = subline.indexOf(':');
            if (!subline.startsWith("-") && colonIndex > 0) {
                int depth = indent / indentLength;
                while (keyPath.size() > depth) {
                    keyPath.remove(keyPath.size() - 1);
                }
                String lineKey = subline.substring(0, colonIndex).trim();
                keyPath.add(lineKey);

                if (!pendingHeaders.isEmpty()) {
                    this.headers.put(Joiner.on(pathSeparator).join(keyPath), pendingHeaders);
                    pendingHeaders = Lists.newArrayList();
                }
            }

            memoryData.append(line).append('\n');
        }

        // Parse remaining text
        super.loadFromString(memoryData.toString());

        // Clear bukkit header
        disableNativeComments();
    }

    /**
     * Save config to file
     */
    public void save() {
        disableNativeComments();
        if (headers.isEmpty() && mainHeader.isEmpty()) {
            try {
                super.save(file);
            } catch (IOException e) {
                Bukkit.getLogger().log(Level.WARNING, "Failed to save file", e);
            }
            return;
        }

        // Custom save
        final int indentLength = Math.max(1, options().indent());
        final String pathSeparator = Character.toString(options().pathSeparator());
        String content = saveToString().replace("\r\n", "\n").replace("\r", "\n");
        StringBuilder fileData = new StringBuilder();
        List<String> keyPath = new ArrayList<>();
        for (String h : mainHeader) {
            // Append main header to top of file
            fileData.append("#> ").append(h).append('\n');
        }

        for (String line : content.split("\n")) {
            if (line.trim().isEmpty()) continue; // Skip empty lines
            int indent = getSuccessiveCharCount(line, ' ');
            String indentText = indent > 0 ? line.substring(0, indent) : "";
            String subline = indent > 0 ? line.substring(indent) : line;
            if (subline.startsWith("#")) {
                // Never duplicate or treat YAML comments emitted by Bukkit as keys
                continue;
            }

            int colonIndex = subline.indexOf(':');
            if (!subline.startsWith("-") && colonIndex > 0) {
                int depth = indent / indentLength;
                while (keyPath.size() > depth) {
                    keyPath.remove(keyPath.size() - 1);
                }
                String lineKey = subline.substring(0, colonIndex).trim();
                keyPath.add(lineKey);

                String fullKey = Joiner.on(pathSeparator).join(keyPath);
                List<String> header = headers.get(fullKey);
                if (header != null) {
                    fileData.append(addHeaderTags(header, indentText));
                }
            }

            fileData.append(line).append('\n');
        }

        // Write data to file in UTF-8
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            writer.write(fileData.toString());
            writer.flush();
        } catch (IOException e) {
            Bukkit.getLogger().log(Level.WARNING, "Failed to save file", e);
        }
    }

    private String addHeaderTags(List<String> header, String indent) {
        StringBuilder builder = new StringBuilder();
        for (String line : header) {
            if (line.isEmpty()) {
                builder.append(indent).append("#\n");
            } else {
                builder.append(indent).append("# ").append(line).append('\n');
            }
        }
        return builder.toString();
    }

    private int getSuccessiveCharCount(String text, char key) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == key) {
                count += 1;
            } else {
                break;
            }
        }
        return count;
    }

}