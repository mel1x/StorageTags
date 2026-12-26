package dev.melix.storagetags.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.melix.storagetags.client.compat.VersionedScreen;
import dev.melix.storagetags.client.config.StorageTagsConfig;
import dev.melix.storagetags.client.data.StorageTag;
import dev.melix.storagetags.client.data.StorageTagStore;
import dev.melix.storagetags.client.gui.WorkshopGui.Tone;
import dev.melix.storagetags.client.gui.WorkshopGui.WorkshopButton;
import dev.melix.storagetags.client.util.StorageTargetHelper;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Cozy wooden workbench / chest-labeling editor with a live mini chest-corner preview,
 * textured dye swatches, recessed warm slots, brass-and-wood scrollbar, and emerald Save button.
 */
public final class TagEditorScreen extends VersionedScreen {
    private static final int[] PALETTE = {
            0xB02E26, 0xE86A17, 0xF0C22B, 0x7FC122,
            0x4A8C3C, 0x1A9E96, 0x35A6DB, 0x3B54B8,
            0x8238B8, 0xC44EB8, 0xE67CA3, 0x8F5A34,
            0xF5F0E6, 0x9C978E, 0x4E4A45, 0x201E1D
    };

    private static final int PANEL_W = 216;
    private static final int PANEL_H = 226;
    private static final int GRID_COLS = 9;
    private static final int GRID_ROWS = 5;
    private static final int SLOT_SIZE = 18;
    private static final int SCROLL_W = 14;
    private static final int THUMB_H = 16;

    private static final int SWATCH_SIZE = 14;
    private static final int SWATCH_GAP = 1;

    private final Identifier dimensionId;
    private final BlockPos targetPos;
    private final boolean hadExistingTag;
    private final Screen parentScreen;

    private final List<CatalogEntry> allItems = new ArrayList<>();
    private final List<CatalogEntry> filteredItems = new ArrayList<>();

    private Item selectedItem;
    private ItemStack selectedStack = ItemStack.EMPTY;
    private int selectedColorRgb;
    private int scrollRow;
    private boolean draggingScroll;

    private EditBox searchBox;
    private EditBox hexBox;
    private WorkshopButton saveBtn;
    private boolean updatingHex;

    private int leftPos;
    private int topPos;
    private int previewX;
    private int previewY;
    private int previewW;
    private int previewH;
    private int swatchX;
    private int swatchY;
    private int gridX;
    private int gridY;
    private int scrollX;
    private int scrollY;
    private int scrollH;

    public TagEditorScreen(Identifier dimensionId, BlockPos targetPos, StorageTag existing, ItemStack heldStack) {
        this(dimensionId, targetPos, existing, heldStack, null);
    }

    public TagEditorScreen(Identifier dimensionId, BlockPos targetPos, StorageTag existing, ItemStack heldStack,
                           Screen parentScreen) {
        super(Component.translatable("storagetags.title"));
        this.dimensionId = dimensionId;
        this.targetPos = targetPos.immutable();
        this.hadExistingTag = existing != null;
        this.parentScreen = parentScreen;

        if (existing != null) {
            Item resolved = StorageTag.resolveItem(existing.itemId());
            setSelectedItem(resolved == Items.AIR ? null : resolved);
            this.selectedColorRgb = existing.colorRgb();
        } else {
            if (heldStack != null && !heldStack.isEmpty()) {
                setSelectedItem(heldStack.getItem());
            } else {
                setSelectedItem(null);
            }
            this.selectedColorRgb = StorageTagsConfig.get().getLastColorRgb();
        }

        buildItemCatalog();
    }

    private void buildItemCatalog() {
        allItems.clear();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) {
                continue;
            }
            ItemStack stack = new ItemStack(item);
            String id = StorageTag.idOf(item).toLowerCase(Locale.ROOT);
            String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
            allItems.add(new CatalogEntry(item, stack, id, name));
        }
        applyFilter("");
    }

    private void setSelectedItem(Item item) {
        this.selectedItem = item;
        this.selectedStack = (item == null || item == Items.AIR) ? ItemStack.EMPTY : new ItemStack(item);
        if (saveBtn != null) {
            saveBtn.active = true;
        }
    }

    private void applyFilter(String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        filteredItems.clear();
        if (needle.isEmpty()) {
            filteredItems.addAll(allItems);
        } else {
            for (CatalogEntry entry : allItems) {
                if (entry.searchName().contains(needle) || entry.searchId().contains(needle)) {
                    filteredItems.add(entry);
                }
            }
        }
        scrollRow = 0;
    }

    @Override
    protected void init() {
        leftPos = (width - PANEL_W) / 2;
        topPos = (height - PANEL_H) / 2;

        // Exact flush-aligned 178px content span (leftPos+19 .. leftPos+197)
        gridX = leftPos + 19;
        previewX = gridX;
        previewY = topPos + 27;
        previewW = 53;
        previewH = 54;

        swatchX = previewX + previewW + 6;
        swatchY = topPos + 27;

        // Middle section: search bar + 9x5 slots + brass scrollbar
        gridY = topPos + 106;
        scrollX = gridX + GRID_COLS * SLOT_SIZE + 2;
        scrollY = gridY;
        scrollH = GRID_ROWS * SLOT_SIZE;

        // Settings gear button (same 11x11 cogwheel sprite scaled down inside 15x15 button)
        addRenderableWidget(new WorkshopButton(
                gridX + 163, topPos + 9, 15, 15,
                Component.translatable("storagetags.config.title"), Tone.WOOD,
                (g, bx, by, bw, bh, color, active) -> {
                    float scale = 0.78F;
                    float draw = 11.0F * scale;
                    WorkshopGui.drawGearIcon(
                            g,
                            Math.round(bx + (bw - draw) * 0.5F),
                            Math.round(by + (bh - draw) * 0.5F),
                            scale,
                            color,
                            0xFF3A2512
                    );
                },
                button -> {
                    if (minecraft != null) {
                        minecraft.setScreenAndShow(new StorageTagsConfigScreen(this));
                    }
                }
        ));

        // Compact HEX EditBox under dye palette
        String prevHex = hexBox != null ? hexBox.getValue() : StorageTag.formatHex(selectedColorRgb);
        hexBox = new EditBox(font, swatchX + 18, topPos + 64, 54, 14,
                Component.translatable("storagetags.editor.custom_color"));
        hexBox.setMaxLength(7);
        hexBox.setValue(prevHex);
        hexBox.setResponder(this::onHexChanged);
        addRenderableWidget(hexBox);

        // Search EditBox with pixel magnifying glass beside it
        String prevSearch = searchBox != null ? searchBox.getValue() : "";
        searchBox = new EditBox(font, gridX + 12, topPos + 88, GRID_COLS * SLOT_SIZE + 2 + SCROLL_W - 12, 14,
                Component.translatable("storagetags.editor.search"));
        searchBox.setHint(Component.translatable("storagetags.editor.search"));
        searchBox.setMaxLength(64);
        searchBox.setValue(prevSearch);
        searchBox.setResponder(this::applyFilter);
        addRenderableWidget(searchBox);

        // Bottom button bar aligned with grid edges (178px span), dynamically sized for any language
        int btnY = topPos + PANEL_H - 27;
        Component heldText = Component.translatable("storagetags.editor.held_item");
        Component removeText = Component.translatable("storagetags.editor.remove");
        Component saveText = Component.translatable("storagetags.editor.save");
        int gap = 3;
        int usable = 178 - gap * 2;
        int wHeld = font.width(heldText) + 12;
        int wRemove = font.width(removeText) + 12;
        int wSave = font.width(saveText) + 14;
        int extra = usable - (wHeld + wRemove + wSave);
        if (extra > 0) {
            int addHeld = extra / 3;
            int addRemove = extra / 3;
            wHeld += addHeld;
            wRemove += addRemove;
            wSave += extra - addHeld - addRemove;
        } else if (extra < 0) {
            float scale = usable / (float) (wHeld + wRemove + wSave);
            wHeld = Math.round(wHeld * scale);
            wRemove = Math.round(wRemove * scale);
            wSave = usable - wHeld - wRemove;
        }

        WorkshopButton heldBtn = new WorkshopButton(
                gridX, btnY, wHeld, 17,
                heldText, Tone.WOOD,
                button -> {
                    if (minecraft != null && minecraft.player != null) {
                        ItemStack held = minecraft.player.getMainHandItem();
                        if (!held.isEmpty()) {
                            setSelectedItem(held.getItem());
                        }
                    }
                }
        );
        heldBtn.active = minecraft != null && minecraft.player != null && !minecraft.player.getMainHandItem().isEmpty();
        addRenderableWidget(heldBtn);

        WorkshopButton removeBtn = new WorkshopButton(
                gridX + wHeld + gap, btnY, wRemove, 17,
                removeText, Tone.TERRACOTTA,
                button -> removeAndClose()
        );
        removeBtn.active = hadExistingTag;
        addRenderableWidget(removeBtn);

        saveBtn = new WorkshopButton(
                gridX + wHeld + gap + wRemove + gap, btnY, wSave, 17,
                saveText, Tone.EMERALD,
                button -> saveAndClose()
        );
        saveBtn.active = true;
        addRenderableWidget(saveBtn);
    }

    private void onHexChanged(String text) {
        if (updatingHex) {
            return;
        }
        Integer parsed = StorageTag.parseHex(text);
        if (parsed != null) {
            selectedColorRgb = parsed;
        }
    }

    private void pickColor(int rgb) {
        selectedColorRgb = rgb & 0x00FFFFFF;
        updatingHex = true;
        hexBox.setValue(StorageTag.formatHex(selectedColorRgb));
        updatingHex = false;
    }

    private void saveAndClose() {
        if (minecraft == null) {
            return;
        }
        String itemId = (selectedItem == null || selectedItem == Items.AIR) ? "minecraft:air" : StorageTag.idOf(selectedItem);
        StorageTag tag = new StorageTag(itemId, selectedColorRgb);
        StorageTagStore store = StorageTagStore.get();
        store.setTag(minecraft, dimensionId, targetPos, tag);
        cleanupSecondaryDoubleChestTag(store);
        StorageTagsConfig config = StorageTagsConfig.get();
        config.setLastColorRgb(selectedColorRgb);
        config.save();
        onClose();
    }

    private void removeAndClose() {
        if (minecraft == null) {
            return;
        }
        StorageTagStore store = StorageTagStore.get();
        store.removeTag(minecraft, dimensionId, targetPos);
        cleanupSecondaryDoubleChestTag(store);
        if (minecraft.player != null) {
            minecraft.player.sendOverlayMessage(Component.translatable("storagetags.message.removed"));
        }
        onClose();
    }

    private void cleanupSecondaryDoubleChestTag(StorageTagStore store) {
        if (minecraft == null || minecraft.level == null) {
            return;
        }
        BlockPos secondary = StorageTargetHelper.getSecondaryPos(
                minecraft.level, targetPos, minecraft.level.getBlockState(targetPos));
        if (secondary != null) {
            store.removeTag(minecraft, dimensionId, secondary);
        }
    }

    private int maxScrollRows() {
        int totalRows = Math.max(1, (filteredItems.size() + GRID_COLS - 1) / GRID_COLS);
        return Math.max(0, totalRows - GRID_ROWS);
    }

    @Override
    protected void extractContent(GuiGraphicsExtractor graphics) {
        extractTransparentBackground(graphics);

        // Cozy wooden workshop board with brass rivets & warm parchment sheet
        WorkshopGui.drawWorkshopPanel(graphics, leftPos, topPos, PANEL_W, PANEL_H);

        // Espresso ink title
        graphics.text(font, title, gridX, topPos + 12, WorkshopGui.INK, false);

        // Live mini chest-corner preview showing the tag on an actual chest lid!
        WorkshopGui.drawChestPreviewWell(
                graphics, previewX, previewY, previewW, previewH,
                selectedColorRgb, selectedStack,
                StorageTagsConfig.get().getScalePercent()
        );

        // 2x8 dye palette
        for (int i = 0; i < PALETTE.length; i++) {
            int col = i % 8;
            int row = i / 8;
            int sx = swatchX + col * (SWATCH_SIZE + SWATCH_GAP);
            int sy = swatchY + row * (SWATCH_SIZE + SWATCH_GAP);
            WorkshopGui.drawDyeSwatch(graphics, sx, sy, SWATCH_SIZE, PALETTE[i], PALETTE[i] == selectedColorRgb);
        }

        // Color chip next to HEX input
        WorkshopGui.drawDyeSwatch(graphics, swatchX, topPos + 64, 14, selectedColorRgb, false);

        // Tiny crisp 1:1 pixel magnifying glass beside search bar
        WorkshopGui.drawSearchIcon(graphics, gridX + 1, topPos + 91);

        // 9x5 warm recessed item slots
        double mouseX = minecraft != null ? minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()) : -1;
        double mouseY = minecraft != null ? minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()) : -1;
        int maxScroll = maxScrollRows();
        scrollRow = Math.max(0, Math.min(scrollRow, maxScroll));
        CatalogEntry hoveredEntry = null;

        for (int row = 0; row < GRID_ROWS; row++) {
            for (int col = 0; col < GRID_COLS; col++) {
                int slotX = gridX + col * SLOT_SIZE;
                int slotY = gridY + row * SLOT_SIZE;
                WorkshopGui.drawRecessedSlot(graphics, slotX, slotY, SLOT_SIZE, SLOT_SIZE);

                int index = (scrollRow + row) * GRID_COLS + col;
                if (index >= filteredItems.size()) {
                    continue;
                }
                CatalogEntry entry = filteredItems.get(index);
                boolean isSelected = entry.item() == selectedItem;
                boolean hovered = mouseX >= slotX + 1 && mouseX < slotX + SLOT_SIZE - 1
                        && mouseY >= slotY + 1 && mouseY < slotY + SLOT_SIZE - 1;

                if (isSelected) {
                    graphics.fill(slotX + 1, slotY + 1, slotX + SLOT_SIZE - 1, slotY + SLOT_SIZE - 1, 0xFF478939);
                    WorkshopGui.drawOutline(graphics, slotX + 1, slotY + 1, SLOT_SIZE - 2, SLOT_SIZE - 2, WorkshopGui.BRASS_LIGHT);
                }

                graphics.item(entry.stack(), slotX + 1, slotY + 1);

                if (hovered) {
                    graphics.fill(slotX + 1, slotY + 1, slotX + SLOT_SIZE - 1, slotY + SLOT_SIZE - 1, 0x55FFF4D6);
                    hoveredEntry = entry;
                }
            }
        }

        // Brass-and-wood scrollbar
        int thumbRange = Math.max(0, (scrollH - 2) - THUMB_H);
        int thumbY = scrollY + 1 + (maxScroll > 0 ? Math.round(thumbRange * (scrollRow / (float) maxScroll)) : 0);
        WorkshopGui.drawScrollbar(graphics, scrollX, scrollY, SCROLL_W, scrollH, thumbY, THUMB_H, maxScroll > 0);

        extractSuperWidgets(graphics);

        if (hoveredEntry != null) {
            graphics.setTooltipForNextFrame(font, hoveredEntry.stack(), (int) mouseX, (int) mouseY);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            double mx = event.x();
            double my = event.y();

            if (maxScrollRows() > 0 && mx >= scrollX && mx < scrollX + SCROLL_W
                    && my >= scrollY && my < scrollY + scrollH) {
                draggingScroll = true;
                updateScrollFromMouse(my);
                return true;
            }

            for (int i = 0; i < PALETTE.length; i++) {
                int col = i % 8;
                int row = i / 8;
                int sx = swatchX + col * (SWATCH_SIZE + SWATCH_GAP);
                int sy = swatchY + row * (SWATCH_SIZE + SWATCH_GAP);
                if (mx >= sx && mx < sx + SWATCH_SIZE && my >= sy && my < sy + SWATCH_SIZE) {
                    pickColor(PALETTE[i]);
                    return true;
                }
            }

            int gridW = GRID_COLS * SLOT_SIZE;
            int gridH = GRID_ROWS * SLOT_SIZE;
            if (mx >= gridX && mx < gridX + gridW && my >= gridY && my < gridY + gridH) {
                int col = (int) ((mx - gridX) / SLOT_SIZE);
                int row = (int) ((my - gridY) / SLOT_SIZE);
                if (col >= 0 && col < GRID_COLS && row >= 0 && row < GRID_ROWS) {
                    int index = (scrollRow + row) * GRID_COLS + col;
                    if (index >= 0 && index < filteredItems.size()) {
                        setSelectedItem(filteredItems.get(index).item());
                        if (doubleClick) {
                            saveAndClose();
                        }
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (draggingScroll && maxScrollRows() > 0) {
            updateScrollFromMouse(event.y());
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingScroll && event.button() == 0) {
            draggingScroll = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    private void updateScrollFromMouse(double mouseY) {
        int maxScroll = maxScrollRows();
        float usable = Math.max(1.0F, (scrollH - 2) - THUMB_H);
        float progress = (float) ((mouseY - (scrollY + 1 + THUMB_H * 0.5F)) / usable);
        scrollRow = Math.max(0, Math.min(maxScroll, Math.round(progress * maxScroll)));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int maxScroll = maxScrollRows();
        int gridW = GRID_COLS * SLOT_SIZE + 2 + SCROLL_W;
        int gridH = GRID_ROWS * SLOT_SIZE;
        if (maxScroll > 0 && mouseX >= gridX && mouseX <= gridX + gridW
                && mouseY >= gridY && mouseY <= gridY + gridH) {
            this.scrollRow = Math.max(0, Math.min(maxScroll, this.scrollRow - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            if (selectedItem != null && selectedItem != Items.AIR) {
                saveAndClose();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreenAndShow(parentScreen);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record CatalogEntry(Item item, ItemStack stack, String searchId, String searchName) {
    }
}
