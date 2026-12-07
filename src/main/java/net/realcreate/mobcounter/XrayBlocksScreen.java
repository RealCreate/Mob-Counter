package net.realcreate.mobcounter;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Which blocks X-ray shows, and the colour of their boxes. With the search box empty it lists the chosen blocks;
 * typing shows every block that matches, with Add/Remove. The buttons at the bottom load a ready-made list.
 */
public class XrayBlocksScreen extends Screen {
	private static final int ROW_H = 22;

	private final @Nullable Screen parent;
	private @Nullable EditBox search;
	private String query = "";
	private int scroll;
	private int listTop, listBottom, listX, listW;
	private final List<AbstractWidget> rowWidgets = new ArrayList<>();
	/** What the visible rows draw next to their buttons: icon and name. */
	private final List<Row> rows = new ArrayList<>();
	private List<String> shown = List.of();
	/** The block list was changed here: the chunks are rebuilt once when the screen closes, not after every click. */
	private boolean listEdited;

	private record Row(String id, @Nullable ItemStack icon, Component name, int y) {}

	public XrayBlocksScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.xray.blocks_title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		listW = Math.min(320, this.width - 16);
		listX = this.width / 2 - listW / 2;
		search = new EditBox(this.font, listX, 24, listW, 18, Component.translatable("mobcounter.xray.search"));
		search.setHint(Component.translatable("mobcounter.xray.search_hint"));
		search.setMaxLength(60);
		search.setValue(query);
		search.setResponder(v -> {
			query = v;
			scroll = 0;
			refreshRows();
		});
		addRenderableWidget(search);

		// Bottom: presets (one row), then Clear and Done.
		int bh = 20;
		int doneY = this.height - bh - 4;
		int presetY = doneY - bh - 4;
		Xray.Preset[] presets = Xray.Preset.values();
		int gap = 4;
		int pw = (listW - gap * (presets.length - 1)) / presets.length;
		for (int i = 0; i < presets.length; i++) {
			Xray.Preset p = presets[i];
			addRenderableWidget(Button.builder(Component.translatable("mobcounter.xray.preset." + p.id), b -> {
						Xray.loadPreset(p);
						listEdited = true;
						refreshRows();
					})
					.tooltip(Tooltip.create(Component.translatable("mobcounter.xray.preset.tip")))
					.bounds(listX + i * (pw + gap), presetY, pw, bh).build());
		}
		int half = (listW - gap) / 2;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.xray.clear"), b -> {
					MobCounterConfig.get().xrayBlocks = new LinkedHashMap<>();
					Xray.listChanged();
					listEdited = true;
					refreshRows();
				})
				.tooltip(Tooltip.create(Component.translatable("mobcounter.xray.clear.tip")))
				.bounds(listX, doneY, half, bh).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(listX + listW - half, doneY, half, bh).build());

		listTop = 48;
		listBottom = presetY - 14;
		setInitialFocus(search);
		refreshRows();
	}

	/** The block ids to list: the chosen ones, or the search results. */
	private List<String> ids() {
		Map<String, String> chosen = MobCounterConfig.get().xrayBlocks;
		String q = query.trim().toLowerCase(Locale.ROOT);
		if (q.isEmpty()) return new ArrayList<>(chosen.keySet());
		List<String> chosenHits = new ArrayList<>(), others = new ArrayList<>();
		for (Block block : BuiltInRegistries.BLOCK) {
			Identifier key = BuiltInRegistries.BLOCK.getKey(block);
			String id = key.toString();
			if (id.equals("minecraft:air") || id.equals("minecraft:cave_air") || id.equals("minecraft:void_air")) continue;
			if (!id.contains(q) && !block.getName().getString().toLowerCase(Locale.ROOT).contains(q)) continue;
			(chosen.containsKey(id) ? chosenHits : others).add(id);
		}
		chosenHits.addAll(others);
		return chosenHits;
	}

	private int visibleRows() {
		return Math.max(1, (listBottom - listTop) / ROW_H);
	}

	private void refreshRows() {
		for (AbstractWidget w : rowWidgets) removeWidget(w);
		rowWidgets.clear();
		rows.clear();
		shown = ids();
		scroll = Math.clamp(scroll, 0, Math.max(0, shown.size() - visibleRows()));
		Map<String, String> chosen = MobCounterConfig.get().xrayBlocks;
		int y = listTop;
		for (int i = scroll; i < shown.size() && i < scroll + visibleRows(); i++) {
			String id = shown.get(i);
			Identifier key = Identifier.tryParse(id);
			Block block = key == null ? null : BuiltInRegistries.BLOCK.getOptional(key).orElse(null);
			ItemStack icon = null;
			if (block != null && Ui.itemsReady() && block.asItem() != Items.AIR) icon = new ItemStack(block.asItem());
			Component name = block != null ? block.getName() : Component.literal(id).withStyle(ChatFormatting.RED);
			rows.add(new Row(id, icon, name, y));

			boolean on = chosen.containsKey(id);
			int bx = listX + listW - 52;
			Button toggle = Button.builder(Component.translatable(on ? "mobcounter.xray.remove" : "mobcounter.xray.add"), b -> {
				Map<String, String> list = new LinkedHashMap<>(MobCounterConfig.get().xrayBlocks);
				if (list.containsKey(id)) list.remove(id);
				else list.put(id, Xray.DEFAULT_COLOR);
				MobCounterConfig.get().xrayBlocks = list;
				Xray.listChanged();
				listEdited = true;
				refreshRows();
			}).bounds(bx, y, 52, 20).build();
			rowWidgets.add(addRenderableWidget(toggle));
			if (on) {
				String colour = chosen.get(id);
				Integer argb = MobCounterConfig.parseColor(colour);
				Button pick = Button.builder(Component.literal("■").withColor(argb != null ? argb & 0xFFFFFF : 0xFFFFFF), b ->
								this.minecraft.gui.setScreen(new ColourPickerScreen(this, Component.translatable("mobcounter.xray.colour", name),
										colour, null, null, c -> {
											if (c == null) return;
											Map<String, String> list = new LinkedHashMap<>(MobCounterConfig.get().xrayBlocks);
											list.put(id, c);
											MobCounterConfig.get().xrayBlocks = list;
											// Only the box colour: no need to rebuild the chunks.
											Xray.listChanged();
											MobCounterConfig.save();
										})))
						.tooltip(Tooltip.create(Component.translatable("mobcounter.xray.colour.tip")))
						.bounds(bx - 24, y, 20, 20).build();
				rowWidgets.add(addRenderableWidget(pick));
			}
			y += ROW_H;
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) return true;
		int before = scroll;
		scroll = Math.clamp(scroll - (int) Math.signum(scrollY) * 2, 0, Math.max(0, shown.size() - visibleRows()));
		if (scroll != before) refreshRows();
		return true;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, this.title, this.width / 2, 8, Ui.WHITE);
		if (search != null && search.getValue().isEmpty() && search.isFocused()) {
			// The box starts focused (so you can type right away), where Minecraft hides the hint: draw it here.
			graphics.text(this.font, Component.translatable("mobcounter.xray.search_hint"), search.getX() + 10, search.getY() + 5, Ui.GRAY, false);
		}
		int nameW = listW - 52 - 24 - 28;
		for (Row r : rows) {
			if (r.icon() != null) graphics.item(r.icon(), listX + 2, r.y() + 2);
			String name = this.font.plainSubstrByWidth(r.name().getString(), nameW);
			graphics.text(this.font, Component.literal(name), listX + 22, r.y() + 6, Ui.WHITE, true);
		}
		if (shown.isEmpty()) {
			graphics.centeredText(this.font, Component.translatable(query.isBlank() ? "mobcounter.xray.empty" : "mobcounter.xray.no_match"),
					this.width / 2, listTop + 8, Ui.GRAY);
		} else {
			int from = scroll + 1, to = Math.min(shown.size(), scroll + visibleRows());
			Component count = shown.size() > visibleRows()
					? Component.translatable("mobcounter.xray.count", from, to, shown.size())
					: Component.translatable(query.isBlank() ? "mobcounter.xray.count_all" : "mobcounter.xray.count_found", shown.size());
			graphics.centeredText(this.font, count, this.width / 2, listBottom + 2, Ui.GRAY);
		}
	}

	@Override
	public void onClose() {
		if (listEdited) Xray.changed();
		MobCounterConfig.save();
		this.minecraft.gui.setScreen(parent);
	}
}
