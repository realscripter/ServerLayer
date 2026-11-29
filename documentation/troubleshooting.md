# Troubleshooting and testing

[Developer Wiki](README.md)

| Symptom | What to check |
| --- | --- |
| Cannot join | Match Minecraft 26.2 and the ServerLayer version on both ends. Check Fabric API and use a direct Paper connection. |
| Content does not load | Accept the download and check `/serverlayer log` for the offer, acceptance and completion. |
| Reload says no new content | Check the filename, archive paths and that you changed supported data or settings. |
| Reload is rejected | Check the content format and limits. The last valid package stays active. |
| An API returns false or an empty handle | Check player readiness, feature settings and consent. Check whether you are opening menus or sending effects too quickly. |
| A model is missing | Check the resource pack and the exact item definition ID. |
| Java changes are missing after reload | Install the new build. `/serverlayer reload` reloads content and its settings. |

Use the [local test server guide](../integration-tests/README.md) to test away from production. Check download acceptance, skipping and cancellation. Test the GUI at different scales and check what happens when permission is withdrawn or a menu is replaced.
