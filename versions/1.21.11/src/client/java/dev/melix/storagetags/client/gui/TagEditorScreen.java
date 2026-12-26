package dev.melix.storagetags.client.gui;

import dev.melix.storagetags.client.config.StorageTagsConfig;
import dev.melix.storagetags.client.data.StorageTag;
import dev.melix.storagetags.client.data.StorageTagStore;
import dev.melix.storagetags.client.gui.WorkshopGui.Tone;
import dev.melix.storagetags.client.gui.WorkshopGui.WorkshopButton;
import dev.melix.storagetags.client.util.StorageTargetHelper;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TagEditorScreen extends Screen {
    private static final int[] PALETTE = {
            0xB02E26, 0xE86A17, 0xF0C22B, 0x7FC122,
            0x4A8C3C, 0x1A9E96, 0x35A6DB, 0x3B54B8,
            0x8238B8, 0xC44EB8, 0xE67CA3, 0x8F5A34,
            0xF5F0E6, 0x9C978E, 0x4E4A45, 0x201E1D
    };

    private static final int PANEL_W = 216, PANEL_H = 226;
    private static final int GRID_COLS = 9, GRID_ROWS = 5, SLOT_SIZE = 18;
    private static final int SCROLL_W = 14, THUMB_H = 16;
    private static final int SWATCH_SIZE = 14, SWATCH_GAP = 1;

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

    private TextFieldWidget searchBox;
    private TextFieldWidget hexBox;
    private WorkshopButton saveBtn;
    private boolean updatingHex;

    private int leftPos, topPos, previewX, previewY, previewW, previewH;
    private int swatchX, swatchY, gridX, gridY, scrollX, scrollY, scrollH;

    public TagEditorScreen(Identifier dimensionId, BlockPos targetPos, StorageTag existing,
                           ItemStack heldStack, Screen parentScreen) {
        super(Text.translatable("storagetags.title"));
        this.dimensionId = dimensionId;
        this.targetPos = targetPos.toImmutable();
        this.hadExistingTag = existing != null;
        this.parentScreen = parentScreen;

        if (existing != null) {
            Item resolved = StorageTag.resolveItem(existing.itemId());
            setSelectedItem(resolved == Items.AIR ? null : resolved);
            this.selectedColorRgb = existing.colorRgb();
        } else {
            setSelectedItem(heldStack != null && !heldStack.isEmpty() ? heldStack.getItem() : null);
            this.selectedColorRgb = StorageTagsConfig.get().getLastColorRgb();
        }
        buildItemCatalog();
    }

    private void buildItemCatalog() {
        allItems.clear();
        for (Item item : Registries.ITEM) {
            if (item == Items.AIR) continue;
            ItemStack stack = new ItemStack(item);
            String id = StorageTag.idOf(item).toLowerCase(Locale.ROOT);
            String name = stack.getName().getString().toLowerCase(Locale.ROOT);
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
        gridX = leftPos + 19;
        previewX = gridX;
        previewY = topPos + 27;
        previewW = 53;
        previewH = 54;
        swatchX = previewX + previewW + 6;
        swatchY = topPos + 27;
        gridY = topPos + 106;
        scrollX = gridX + GRID_COLS * SLOT_SIZE + 2;
        scrollY = gridY;
        scrollH = GRID_ROWS * SLOT_SIZE;

        addDrawableChild(new WorkshopButton(
                gridX + 163, topPos + 9, 15, 15,
                Text.translatable("storagetags.config.title"), Tone.WOOD,
                (g, bx, by, bw, bh, color, active) -> {
                    float scale = 0.78F;
                    float draw = 11.0F * scale;
                    WorkshopGui.drawGearIcon(g, Math.round(bx + (bw - draw) * 0.5F),
                            Math.round(by + (bh - draw) * 0.5F), scale, color, 0xFF3A2512);
                },
                button -> { if (client != null) client.setScreen(new StorageTagsConfigScreen(this)); }
        ));

        String prevHex = hexBox != null ? hexBox.getText() : StorageTag.formatHex(selectedColorRgb);
        hexBox = new TextFieldWidget(textRenderer, swatchX + 18, topPos + 64, 54, 14,
                Text.translatable("storagetags.editor.custom_color"));
        hexBox.setMaxLength(7);
        hexBox.setText(prevHex);
        hexBox.setChangedListener(this::onHexChanged);
        addDrawableChild(hexBox);

        String prevSearch = searchBox != null ? searchBox.getText() : "";
        searchBox = new TextFieldWidget(textRenderer, gridX + 12, topPos + 88, GRID_COLS * SLOT_SIZE + 2 + SCROLL_W - 12, 14,
                Text.translatable("storagetags.editor.search"));
        searchBox.setPlaceholder(Text.translatable("storagetags.editor.search"));
        searchBox.setMaxLength(64);
        searchBox.setText(prevSearch);
        searchBox.setChangedListener(this::applyFilter);
        addDrawableChild(searchBox);

        int btnY = topPos + PANEL_H - 27;
        Text heldText = Text.translatable("storagetags.editor.held_item");
        Text removeText = Text.translatable("storagetags.editor.remove");
        Text saveText = Text.translatable("storagetags.editor.save");
        int gap = 3;
        int usable = 178 - gap * 2;
        int wHeld = textRenderer.getWidth(heldText) + 12;
        int wRemove = textRenderer.getWidth(removeText) + 12;
        int wSave = textRenderer.getWidth(saveText) + 14;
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

        WorkshopButton heldBtn = new WorkshopButton(gridX, btnY, wHeld, 17,
                heldText, Tone.WOOD, button -> {
            if (client != null && client.player != null) {
                ItemStack held = client.player.getMainHandStack();
                if (!held.isEmpty()) setSelectedItem(held.getItem());
            }
        });
        heldBtn.active = client != null && client.player != null && !client.player.getMainHandStack().isEmpty();
        addDrawableChild(heldBtn);

        WorkshopButton removeBtn = new WorkshopButton(gridX + wHeld + gap, btnY, wRemove, 17,
                removeText, Tone.TERRACOTTA, button -> removeAndClose());
        removeBtn.active = hadExistingTag;
        addDrawableChild(removeBtn);

        saveBtn = new WorkshopButton(gridX + wHeld + gap + wRemove + gap, btnY, wSave, 17,
                saveText, Tone.EMERALD, button -> saveAndClose());
        saveBtn.active = true;
        addDrawableChild(saveBtn);
    }

    private void onHexChanged(String text) {
        if (updatingHex) return;
        Integer parsed = StorageTag.parseHex(text);
        if (parsed != null) selectedColorRgb = parsed;
    }

    private void pickColor(int rgb) {
        selectedColorRgb = rgb & 0x00FFFFFF;
        updatingHex = true;
        hexBox.setText(StorageTag.formatHex(selectedColorRgb));
        updatingHex = false;
    }

    private void saveAndClose() {
        if (client == null) return;
        String itemId = (selectedItem == null || selectedItem == Items.AIR) ? "minecraft:air" : StorageTag.idOf(selectedItem);
        StorageTag tag = new StorageTag(itemId, selectedColorRgb);
        StorageTagStore store = StorageTagStore.get();
        store.setTag(client, dimensionId, targetPos, tag);
        cleanupSecondary(store);
        StorageTagsConfig config = StorageTagsConfig.get();
        config.setLastColorRgb(selectedColorRgb);
        config.save();
        close();
    }

    private void removeAndClose() {
        if (client == null) return;
        StorageTagStore store = StorageTagStore.get();
        store.removeTag(client, dimensionId, targetPos);
        cleanupSecondary(store);
        if (client.player != null) client.player.sendMessage(Text.translatable("storagetags.message.removed"), true);
        close();
    }

    private void cleanupSecondary(StorageTagStore store) {
        if (client == null || client.world == null) return;
        BlockPos secondary = StorageTargetHelper.getSecondaryPos(client.world, targetPos, client.world.getBlockState(targetPos));
        if (secondary != null) store.removeTag(client, dimensionId, secondary);
    }

    private int maxScrollRows() {
        int totalRows = Math.max(1, (filteredItems.size() + GRID_COLS - 1) / GRID_COLS);
        return Math.max(0, totalRows - GRID_ROWS);
    }


    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Rendered manually before the workshop panel to prevent vanilla blur from covering it.
    }

    @Override
    public void render(DrawContext g, int mouseX, int mouseY, float deltaTicks) {
        renderInGameBackground(g);
        WorkshopGui.drawWorkshopPanel(g, leftPos, topPos, PANEL_W, PANEL_H);
        g.drawText(textRenderer, title, gridX, topPos + 12, WorkshopGui.INK, false);

        WorkshopGui.drawChestPreviewWell(g, previewX, previewY, previewW, previewH,
                selectedColorRgb, selectedStack, StorageTagsConfig.get().getScalePercent());

        for (int i = 0; i < PALETTE.length; i++) {
            int sx = swatchX + (i % 8) * (SWATCH_SIZE + SWATCH_GAP);
            int sy = swatchY + (i / 8) * (SWATCH_SIZE + SWATCH_GAP);
            WorkshopGui.drawDyeSwatch(g, sx, sy, SWATCH_SIZE, PALETTE[i], PALETTE[i] == selectedColorRgb);
        }
        WorkshopGui.drawDyeSwatch(g, swatchX, topPos + 64, 14, selectedColorRgb, false);
        WorkshopGui.drawSearchIcon(g, gridX + 1, topPos + 91);

        int maxScroll = maxScrollRows();
        scrollRow = Math.max(0, Math.min(scrollRow, maxScroll));
        CatalogEntry hoveredEntry = null;

        for (int row = 0; row < GRID_ROWS; row++) {
            for (int col = 0; col < GRID_COLS; col++) {
                int slotX = gridX + col * SLOT_SIZE;
                int slotY = gridY + row * SLOT_SIZE;
                WorkshopGui.drawRecessedSlot(g, slotX, slotY, SLOT_SIZE, SLOT_SIZE);
                int index = (scrollRow + row) * GRID_COLS + col;
                if (index >= filteredItems.size()) continue;
                CatalogEntry entry = filteredItems.get(index);
                boolean isSelected = entry.item() == selectedItem;
                boolean hovered = mouseX >= slotX + 1 && mouseX < slotX + SLOT_SIZE - 1
                        && mouseY >= slotY + 1 && mouseY < slotY + SLOT_SIZE - 1;
                if (isSelected) {
                    g.fill(slotX + 1, slotY + 1, slotX + SLOT_SIZE - 1, slotY + SLOT_SIZE - 1, 0xFF478939);
                    WorkshopGui.drawOutline(g, slotX + 1, slotY + 1, SLOT_SIZE - 2, SLOT_SIZE - 2, WorkshopGui.BRASS_LIGHT);
                }
                g.drawItem(entry.stack(), slotX + 1, slotY + 1);
                if (hovered) {
                    g.fill(slotX + 1, slotY + 1, slotX + SLOT_SIZE - 1, slotY + SLOT_SIZE - 1, 0x55FFF4D6);
                    hoveredEntry = entry;
                }
            }
        }

        int thumbRange = Math.max(0, (scrollH - 2) - THUMB_H);
        int thumbY = scrollY + 1 + (maxScroll > 0 ? Math.round(thumbRange * (scrollRow / (float) maxScroll)) : 0);
        WorkshopGui.drawScrollbar(g, scrollX, scrollY, SCROLL_W, scrollH, thumbY, THUMB_H, maxScroll > 0);

        super.render(g, mouseX, mouseY, deltaTicks);
        if (hoveredEntry != null) g.drawItemTooltip(textRenderer, hoveredEntry.stack(), mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0) {
            double mx = click.x(), my = click.y();
            if (maxScrollRows() > 0 && mx >= scrollX && mx < scrollX + SCROLL_W && my >= scrollY && my < scrollY + scrollH) {
                draggingScroll = true;
                updateScrollFromMouse(my);
                return true;
            }
            for (int i = 0; i < PALETTE.length; i++) {
                int sx = swatchX + (i % 8) * (SWATCH_SIZE + SWATCH_GAP);
                int sy = swatchY + (i / 8) * (SWATCH_SIZE + SWATCH_GAP);
                if (mx >= sx && mx < sx + SWATCH_SIZE && my >= sy && my < sy + SWATCH_SIZE) {
                    pickColor(PALETTE[i]);
                    return true;
                }
            }
            int gridW = GRID_COLS * SLOT_SIZE, gridH = GRID_ROWS * SLOT_SIZE;
            if (mx >= gridX && mx < gridX + gridW && my >= gridY && my < gridY + gridH) {
                int col = (int) ((mx - gridX) / SLOT_SIZE);
                int row = (int) ((my - gridY) / SLOT_SIZE);
                int index = (scrollRow + row) * GRID_COLS + col;
                if (col >= 0 && col < GRID_COLS && row >= 0 && row < GRID_ROWS && index >= 0 && index < filteredItems.size()) {
                    setSelectedItem(filteredItems.get(index).item());
                    if (doubled) saveAndClose();
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (draggingScroll && maxScrollRows() > 0) {
            updateScrollFromMouse(click.y());
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (draggingScroll && click.button() == 0) {
            draggingScroll = false;
            return true;
        }
        return super.mouseReleased(click);
    }

    private void updateScrollFromMouse(double mouseY) {
        int maxScroll = maxScrollRows();
        float usable = Math.max(1.0F, (scrollH - 2) - THUMB_H);
        float progress = (float) ((mouseY - (scrollY + 1 + THUMB_H * 0.5F)) / usable);
        scrollRow = Math.max(0, Math.min(maxScroll, Math.round(progress * maxScroll)));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int maxScroll = maxScrollRows();
        int gridW = GRID_COLS * SLOT_SIZE + 2 + SCROLL_W;
        int gridH = GRID_ROWS * SLOT_SIZE;
        if (maxScroll > 0 && mouseX >= gridX && mouseX <= gridX + gridW && mouseY >= gridY && mouseY <= gridY + gridH) {
            this.scrollRow = Math.max(0, Math.min(maxScroll, this.scrollRow - (int) Math.signum(verticalAmount)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == InputUtil.GLFW_KEY_ENTER || input.key() == InputUtil.GLFW_KEY_KP_ENTER) {
            if (selectedItem != null && selectedItem != Items.AIR) {
                saveAndClose();
                return true;
            }
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parentScreen);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private record CatalogEntry(Item item, ItemStack stack, String searchId, String searchName) {}
}
