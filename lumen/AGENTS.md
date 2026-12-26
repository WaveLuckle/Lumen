# Lumen Visuals — задание для ИИ-агента
Клиентский Fabric-мод, Minecraft 26.4.1, Java 25, без маппингов (игра не обфусцирована).
1. Запусти `./gradlew build` (Windows: `gradlew.bat build`). Готовый мод: `build/libs/lumen-2.0.0.jar`.
2. Код ещё НЕ компилировался. Если есть ошибки, сверяйся с исходниками игры (`./gradlew genSources`), не угадывай.
3. Учти: ввод в 26.4 идёт через SDL (SDLScancode, не GLFW), HUD рисуется через GuiGraphicsExtractor.
4. Мод только косметический: не добавляй читы и видимость сквозь стены.
