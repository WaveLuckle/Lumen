package dev.lumen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

public final class Config {
    public enum Cat {
        WORLD("Мир"), COMBAT("Бой"), HUD("HUD");
        public final String title;
        Cat(String title) { this.title = title; }
    }

    public enum Feature {
        HAT(Cat.WORLD, "China Hat", true),
        HALO(Cat.WORLD, "Нимб", false),
        WINGS(Cat.WORLD, "Крылья", false),
        ORBS(Cat.WORLD, "Сферы вокруг", false),
        AURA(Cat.WORLD, "Аура под ногами", false),
        TRAIL(Cat.WORLD, "Шлейф", true),
        LINE(Cat.WORLD, "Линия следа", false),
        JUMP(Cat.WORLD, "Круги прыжка", true),
        LAND(Cat.WORLD, "Круг приземления", true),
        STEPS(Cat.WORLD, "Следы шагов", false),
        FIREFLIES(Cat.WORLD, "Светлячки", false),
        SNOW(Cat.WORLD, "Снегопад", false),
        STARS(Cat.WORLD, "Звёзды", false),
        BLOCK(Cat.WORLD, "Подсветка блока", true),
        PROJECTILES(Cat.WORLD, "Следы снарядов", true),
        SPARKS(Cat.COMBAT, "Искры удара", true),
        HEARTS(Cat.COMBAT, "Сердечки", false),
        WAVE(Cat.COMBAT, "Ударная волна", true),
        MARKER(Cat.COMBAT, "Маркер цели", true),
        GHOSTS(Cat.COMBAT, "Призраки цели", false),
        BOX(Cat.COMBAT, "Бокс цели", false),
        BEAM(Cat.COMBAT, "Луч при убийстве", true),
        DAMAGE(Cat.COMBAT, "Числа урона", true),
        HITMARKER(Cat.COMBAT, "Хитмаркер", true),
        HIT_SOUND(Cat.COMBAT, "Звук удара", false),
        KILL_SOUND(Cat.COMBAT, "Звук убийства", false),
        WATERMARK(Cat.HUD, "Ватермарка", true),
        TARGET_HUD(Cat.HUD, "Target HUD", true),
        MODULES(Cat.HUD, "Список функций", false),
        COORDS(Cat.HUD, "Координаты", true),
        NETHER(Cat.HUD, "Коорд. Незера", false),
        DIRECTION(Cat.HUD, "Направление", false),
        SPEED(Cat.HUD, "Скорость", false),
        KEYS(Cat.HUD, "Нажатия клавиш", true),
        CPS(Cat.HUD, "CPS", false),
        COMBO(Cat.HUD, "Комбо", false),
        REACH(Cat.HUD, "Дистанция удара", false),
        KILLS(Cat.HUD, "Счётчик убийств", false),
        ARMOR(Cat.HUD, "Броня", true),
        POTIONS(Cat.HUD, "Эффекты зелий", true),
        TOTEMS(Cat.HUD, "Тотемы", false),
        ARROWS(Cat.HUD, "Стрелы", false),
        CLOCK(Cat.HUD, "Часы", false),
        SESSION(Cat.HUD, "Время сессии", false),
        MEMORY(Cat.HUD, "Память", false),
        BIOME(Cat.HUD, "Биом", false),
        CROSSHAIR(Cat.HUD, "Кольцо прицела", false),
        VIGNETTE(Cat.HUD, "Мало HP", true),
        NOTIFY(Cat.HUD, "Уведомления", true);

        public final Cat cat;
        public final String title;
        public final boolean def;
        public boolean on;

        Feature(Cat cat, String title, boolean def) {
            this.cat = cat;
            this.title = title;
            this.def = this.on = def;
        }
    }

    private static final int[][] THEMES = {
            {0x7C5CFF, 0x35D0FF}, {0xFF4D8D, 0xFFB347}, {0x2BFFB3, 0x2B8CFF}, {0xFFFFFF, 0x8A8FA8}, {0xFF3B3B, 0x8B0000}, {0xFFD36B, 0xFF7A18}
    };
    private static final String[] NAMES = {"Nebula", "Sunset", "Mint", "Mono", "Blood", "Gold"};
    private static int theme;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("lumen.properties");
    }

    public static String themeName() { return NAMES[theme]; }

    public static void nextTheme() { theme = (theme + 1) % THEMES.length; }

    /** Плавный перелив между двумя цветами темы; phase 0..1. */
    public static int color(double phase, float alpha) {
        double t = 0.5 + 0.5 * Math.sin((phase + System.nanoTime() / 3.0e9) * Math.PI * 2);
        int a = THEMES[theme][0], b = THEMES[theme][1], rgb = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int x = (a >> shift) & 255, y = (b >> shift) & 255;
            rgb |= (int) (x + (y - x) * t) << shift;
        }
        return rgb | (int) (Math.clamp(alpha, 0f, 1f) * 255) << 24;
    }

    public static void load() {
        if (!Files.exists(file())) return;
        Properties p = new Properties();
        try (var in = Files.newInputStream(file())) {
            p.load(in);
            for (Feature f : Feature.values()) f.on = Boolean.parseBoolean(p.getProperty(f.name(), Boolean.toString(f.def)));
            theme = Math.floorMod(Integer.parseInt(p.getProperty("theme", "0")), THEMES.length);
        } catch (IOException | NumberFormatException e) {
            System.err.println("[Lumen] config load failed: " + e);
        }
    }

    public static void save() {
        Properties p = new Properties();
        for (Feature f : Feature.values()) p.setProperty(f.name(), Boolean.toString(f.on));
        p.setProperty("theme", Integer.toString(theme));
        try (var out = Files.newOutputStream(file())) {
            p.store(out, "Lumen Visuals");
        } catch (IOException e) {
            System.err.println("[Lumen] config save failed: " + e);
        }
    }
}
