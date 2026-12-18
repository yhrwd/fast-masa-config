package fastui.yure.client.scan;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase.ConfigOptionWrapper;
import fi.dy.masa.malilib.gui.interfaces.IConfigGui;
import fi.dy.masa.malilib.gui.interfaces.IConfigGuiAllTab;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConfigGuiGroupScannerTest {
    private static final class Screen {
        private enum ConfigGuiTab { ALL, GENERIC, UNAVAILABLE, VISUALS }
        private static ConfigGuiTab tab = ConfigGuiTab.GENERIC;
    }

    @Test
    void skipsAggregateAndBrokenTabsAndRestoresTheOriginalSelection() {
        IConfigGui gui = (IConfigGui) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IConfigGui.class, IConfigGuiAllTab.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("getConfigs")) throw new AssertionError(method);
                    return switch (Screen.tab) {
                        case ALL -> throw new AssertionError("Aggregate tab should be skipped");
                        case UNAVAILABLE -> throw new NoClassDefFoundError("optional dependency");
                        default -> List.of(option(Screen.tab.name()));
                    };
                });

        var groups = ConfigGuiGroupScanner.collectGroups(new Screen(), gui);
        assertEquals(List.of("GENERIC", "VISUALS"), groups.stream().map(ConfigGuiGroupScanner.Group::id).toList());
        assertEquals(Screen.ConfigGuiTab.GENERIC, Screen.tab);
    }

    private ConfigOptionWrapper option(String name) {
        IConfigBase config = (IConfigBase) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IConfigBase.class}, (proxy, method, args) -> name);
        return new ConfigOptionWrapper(config);
    }
}
