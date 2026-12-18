package fastui.yure.config;

import fastui.yure.FastMasaConfig;

public record GroupItem(String modId, String groupId, String configName, boolean expanded) {
    public GroupItem {
        if (FastMasaConfig.MOD_ID.equals(modId) && FastMasaConfigs.QuickPanel.GROUP_ID.equals(groupId)) {
            groupId = "Generic";
        }
    }

    public boolean isSameTarget(String modId, String groupId, String configName) {
        return this.modId.equals(modId) && this.groupId.equals(groupId) && this.configName.equals(configName);
    }

    public GroupItem withExpanded(boolean expanded) {
        return new GroupItem(this.modId, this.groupId, this.configName, expanded);
    }
}
