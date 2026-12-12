package com.shokiteufel.shokimod.compat;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.ShokiConfigEditor;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.github.notenoughupdates.moulconfig.gui.GuiContext;
import io.github.notenoughupdates.moulconfig.gui.GuiElementComponent;
import io.github.notenoughupdates.moulconfig.platform.MoulConfigScreenComponent;
import io.github.notenoughupdates.moulconfig.processor.ConfigProcessorDriver;
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor;
import net.minecraft.network.chat.Component;

public class ModMenuIntegration implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        // parent receives the "ModMenu screen (the screen to return to after closing)"
        return parent -> {
            try {
                // Create the MoulConfig screen with the same steps as implemented in ShokiMod.java
                MoulConfigProcessor<ModConfig> processor = MoulConfigProcessor.withDefaults(ModConfig.INSTANCE);
                ConfigProcessorDriver driver = new ConfigProcessorDriver(processor);
                driver.processConfig(ModConfig.INSTANCE);

                ShokiConfigEditor editor = new ShokiConfigEditor(processor);
                editor.restoreLast();
                GuiElementComponent editorComponent = new GuiElementComponent(editor);
                GuiContext guiContext = new GuiContext(editorComponent);

                // Passing parent as the third argument makes closing the config screen return to ModMenu
                return new MoulConfigScreenComponent(
                        Component.literal("ShokiMod Configuration"),
                        guiContext,
                        parent
                );
            } catch (Exception e) {
                System.err.println("Failed to create MoulConfig screen for ModMenu!");
                e.printStackTrace();
                // If an error occurs, return the original screen (ModMenu) unchanged to be safe
                return parent;
            }
        };
    }
}