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
        RIBBON(Cat.WORLD, "Лента движения", false),
        GLYPHS(Cat.WORLD, "Руны", false),
        ORBITAL(Cat.WORLD, "Орбиты", false),
        AURORA(Cat.WORLD, "Северное сияние", false),
        GLOW_FOOTSTEPS(Cat.WORLD, "Светящиеся шаги", false),
        DUST_PUFFS(Cat.WORLD, "Пыль при движении", false),
        LANDING_DUST(Cat.WORLD, "Пыль при посадке", false),
        WATER_RIPPLES(Cat.WORLD, "Круги на воде", false),
        SWIM_BUBBLES(Cat.WORLD, "Пузырьки при плавании", false),
        SNOW_TRAIL(Cat.WORLD, "Снежный след", false),
        LEAF_TRAIL(Cat.WORLD, "Листовой след", false),
        PETAL_BURST(Cat.WORLD, "Лепестки", false),
        AMBIENT_MOTES(Cat.WORLD, "Парящие частицы", false),
        UNDERFOOT_SIGIL(Cat.WORLD, "Знак под ногами", false),
        BLOCK_PULSE(Cat.WORLD, "Пульс блока", false),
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
        CRIT_TEXT(Cat.COMBAT, "Текст критического удара", false),
        HEAL_TEXT(Cat.COMBAT, "Текст лечения", false),
        ABSORB_TEXT(Cat.COMBAT, "Поглощённый урон", false),
        COMBO_POPUP(Cat.COMBAT, "Всплывающее комбо", false),
        HIT_FLASH(Cat.COMBAT, "Вспышка попадания", false),
        CRIT_BURST(Cat.COMBAT, "Всплеск критического удара", false),
        DAMAGE_RING(Cat.COMBAT, "Кольцо урона", false),
        TARGET_PULSE(Cat.COMBAT, "Пульс цели", false),
        KILL_CONFETTI(Cat.COMBAT, "Конфетти при убийстве", false),
        KILL_BURST(Cat.COMBAT, "Всплеск при убийстве", false),
        KILL_BADGE(Cat.COMBAT, "Значок убийства", false),
        HIT_COUNT(Cat.COMBAT, "Счётчик попаданий", false),
        COMBO_METER(Cat.COMBAT, "Шкала комбо", false),
        TARGET_HEALTH_BAR(Cat.COMBAT, "Полоса здоровья цели", false),
        LAST_HIT_TIME(Cat.COMBAT, "Время после удара", false),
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
        FPS(Cat.HUD, "Счётчик FPS", false),
        PING(Cat.HUD, "Пинг", false),
        HEALTH(Cat.HUD, "Здоровье", false),
        HUNGER(Cat.HUD, "Голод", false),
        EXPERIENCE(Cat.HUD, "Опыт", false),
        LEVEL(Cat.HUD, "Уровень", false),
        HELD_ITEM(Cat.HUD, "Предмет в руке", false),
        ITEM_DURABILITY(Cat.HUD, "Прочность предмета", false),
        ARMOR_STATUS(Cat.HUD, "Прочность брони", false),
        EFFECT_COUNT(Cat.HUD, "Количество эффектов", false),
        DIMENSION(Cat.HUD, "Измерение", false),
        WORLD_TIME(Cat.HUD, "Время мира", false),
        WEATHER(Cat.HUD, "Погода", false),
        LIGHT_LEVEL(Cat.HUD, "Уровень освещения", false),
        ROTATION(Cat.HUD, "Поворот камеры", false),
        CHUNK_POS(Cat.HUD, "Координаты чанка", false),
        SATURATION(Cat.HUD, "Насыщение", false),
        MOVEMENT(Cat.HUD, "Состояние движения", false),
        MUSIC_HUD(Cat.HUD, "Музыкальный виджет", false),
        TARGET_ITEM(Cat.HUD, "Предмет цели", false),
        VERTICAL_SPEED(Cat.HUD, "Вертикальная скорость", false),
        CROSSHAIR(Cat.HUD, "Кольцо прицела", false),
        VIGNETTE(Cat.HUD, "Мало HP", true),
        NOTIFY(Cat.HUD, "Уведомления", true);

        public final Cat cat;
        public final String title;
        public final boolean def;
        public boolean on;
        public float scale = 1f;
        public float speed = 1f;
        public float opacity = 1f;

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
    private static boolean animatedTheme = true;
    private static long colorUpdateTime;
    private static double colorTime;
    private static int colorTheme = -1;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("lumen.properties");
    }

    public static String themeName() { return NAMES[theme]; }

    public static void nextTheme() { theme = (theme + 1) % THEMES.length; }

    public static boolean animatedTheme() { return animatedTheme; }

    public static void toggleAnimatedTheme() { animatedTheme = !animatedTheme; }

    /** Плавный перелив между двумя цветами темы; phase 0..1. */
    public static int color(double phase, float alpha) {
        long now = System.nanoTime();
        if (colorTheme != theme || now - colorUpdateTime >= 50_000_000L) {
            colorUpdateTime = now;
            colorTime = now / 3.0e9;
            colorTheme = theme;
        }
        double t = animatedTheme ? 0.5 + 0.5 * Math.sin((phase + colorTime) * Math.PI * 2) : 0.5;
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
            for (Feature f : Feature.values()) {
                f.on = Boolean.parseBoolean(p.getProperty(f.name(), Boolean.toString(f.def)));
                f.scale = readFloat(p, f.name() + ".scale", 1f, 0.25f, 2f);
                f.speed = readFloat(p, f.name() + ".speed", 1f, 0f, 3f);
                f.opacity = readFloat(p, f.name() + ".opacity", 1f, 0.1f, 1f);
            }
            theme = Math.floorMod(Integer.parseInt(p.getProperty("theme", "0")), THEMES.length);
            animatedTheme = Boolean.parseBoolean(p.getProperty("animatedTheme", "true"));
        } catch (IOException | NumberFormatException e) {
            System.err.println("[Lumen] config load failed: " + e);
        }
    }

    private static float readFloat(Properties p, String key, float fallback, float min, float max) {
        try {
            float value = Float.parseFloat(p.getProperty(key, Float.toString(fallback)));
            if (!Float.isFinite(value)) throw new NumberFormatException("value must be finite");
            return Math.clamp(value, min, max);
        } catch (NumberFormatException e) {
            System.err.println("[Lumen] invalid config value for " + key + ": " + e);
            return fallback;
        }
    }

    public static void save() {
        Properties p = new Properties();
        for (Feature f : Feature.values()) {
            p.setProperty(f.name(), Boolean.toString(f.on));
            p.setProperty(f.name() + ".scale", Float.toString(f.scale));
            p.setProperty(f.name() + ".speed", Float.toString(f.speed));
            p.setProperty(f.name() + ".opacity", Float.toString(f.opacity));
        }
        p.setProperty("theme", Integer.toString(theme));
        p.setProperty("animatedTheme", Boolean.toString(animatedTheme));
        try (var out = Files.newOutputStream(file())) {
            p.store(out, "Lumen Visuals");
        } catch (IOException e) {
            System.err.println("[Lumen] config save failed: " + e);
        }
    }
}
