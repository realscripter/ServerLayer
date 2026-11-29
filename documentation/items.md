# Items and models

[Developer Wiki](README.md)

Start with a Minecraft material. Define the custom item appearance in a resource pack under `assets/<namespace>/items/<name>.json` and include its model and textures in that pack. Pass the matching namespaced ID to ServerLayer.

- `PackItem.create` creates a stack with a persistent ID, name, lore, optional glint and optional model.
- `PackItem.matches` checks against a definition. `PackItem.identify` reads the stored ID. Check your gameplay rules before using the stack.
- `PackItem.preview` creates a menu layer using the base material and model. When the model definition is missing, the menu can show the base material.
- `PackModel.item` creates a stack with a model. `PackModel.blockVisual` spawns a non-persistent visual display at a block location.

Your Paper plugin owns interaction, collision, mining, drops and display cleanup. The current API uses backing materials and resource packs. Native registry entries and direct Blockbench import are outside the current API.
