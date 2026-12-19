package com.k8bus.cleanshave;

import com.k8bus.cleanshave.mixin.ListPoolElementAccessor;
import com.k8bus.cleanshave.mixin.PoolElementStructurePieceAccessor;
import com.k8bus.cleanshave.mixin.SinglePoolElementInvoker;
import com.k8bus.cleanshave.mixin.StructureTemplateAccessor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.EmptyPoolElement;
import net.minecraft.world.level.levelgen.structure.pools.ListPoolElement;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import org.jetbrains.annotations.Nullable;

/**
 * Resolves and caches {@link FootprintField}s for {@link StructureTemplate}s
 * so {@code Beardifier} adapts terrain to real structure blocks instead of
 * empty bounding-box padding or air-only connector plates.
 */
public final class StructureFootprintCache {
	private static final long MAX_FIELD_CELLS = 256L * 256L;
	private static final Map<StructureTemplate, TemplateFootprints> CACHE = new WeakHashMap<>();

	private record TemplateFootprints(FootprintField baseField, FootprintField allField) {
	}

	private StructureFootprintCache() {
	}

	public static @Nullable PieceFootprint resolve(StructurePiece piece, TerrainAdjustment adjustment) {
		if (!(piece instanceof PoolElementStructurePiece poolPiece)) {
			return null;
		}
		StructureTemplateManager manager = ((PoolElementStructurePieceAccessor) poolPiece).cleanshave$getStructureTemplateManager();
		List<PieceFootprint.Entry> entries = new ArrayList<>();
		boolean useBaseLayerOnly = adjustment == TerrainAdjustment.BEARD_THIN;
		boolean ok = collectEntries(
				poolPiece.getElement(),
				manager,
				poolPiece.getPosition(),
				poolPiece.getRotation(),
				useBaseLayerOnly,
				entries
		);
		if (!ok) {
			return null;
		}
		return PieceFootprint.of(entries.toArray(new PieceFootprint.Entry[0]));
	}

	private static boolean collectEntries(
			StructurePoolElement element,
			StructureTemplateManager manager,
			BlockPos position,
			Rotation rotation,
			boolean useBaseLayerOnly,
			List<PieceFootprint.Entry> out
	) {
		if (element instanceof EmptyPoolElement) {
			return true;
		}
		if (element instanceof ListPoolElement listElement) {
			for (StructurePoolElement child : ((ListPoolElementAccessor) listElement).cleanshave$getElements()) {
				if (!collectEntries(child, manager, position, rotation, useBaseLayerOnly, out)) {
					return false;
				}
			}
			return true;
		}
		if (element instanceof SinglePoolElement singleElement) {
			StructureTemplate template = ((SinglePoolElementInvoker) singleElement).cleanshave$getTemplate(manager);
			TemplateFootprints footprints = getOrCompute(template);
			if (footprints == null) {
				return false;
			}
			FootprintField field = useBaseLayerOnly ? footprints.baseField : footprints.allField;
			if (!field.isEmpty()) {
				BoundingBox box = singleElement.getBoundingBox(manager, position, rotation);
				out.add(new PieceFootprint.Entry(box, rotation, field));
			}
			return true;
		}
		// Unknown element type (e.g. FeaturePoolElement): fall back to vanilla bounding box.
		return false;
	}

	private static @Nullable TemplateFootprints getOrCompute(StructureTemplate template) {
		synchronized (CACHE) {
			if (CACHE.containsKey(template)) {
				return CACHE.get(template);
			}
		}
		TemplateFootprints computed = compute(template);
		synchronized (CACHE) {
			CACHE.put(template, computed);
		}
		return computed;
	}

	private static @Nullable TemplateFootprints compute(StructureTemplate template) {
		Vec3i size = template.getSize();
		int sizeX = size.getX();
		int sizeY = size.getY();
		int sizeZ = size.getZ();
		if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) {
			return new TemplateFootprints(FootprintField.EMPTY, FootprintField.EMPTY);
		}
		long paddedCells = (sizeX + FootprintField.PAD * 2L) * (sizeZ + FootprintField.PAD * 2L);
		if (paddedCells > MAX_FIELD_CELLS) {
			return null;
		}

		List<StructureTemplate.Palette> palettes = ((StructureTemplateAccessor) template).cleanshave$getPalettes();
		if (palettes.isEmpty()) {
			return new TemplateFootprints(FootprintField.EMPTY, FootprintField.EMPTY);
		}

		int area = sizeX * sizeZ;
		boolean[] allOccupied = new boolean[area];
		int minSolidY = Integer.MAX_VALUE;

		for (StructureTemplate.Palette palette : palettes) {
			for (StructureTemplate.StructureBlockInfo info : palette.blocks()) {
				if (isIgnored(info.state())) {
					continue;
				}
				BlockPos pos = info.pos();
				int x = pos.getX();
				int y = pos.getY();
				int z = pos.getZ();
				if (x < 0 || x >= sizeX || z < 0 || z >= sizeZ) {
					continue;
				}
				allOccupied[z * sizeX + x] = true;
				if (y < minSolidY) {
					minSolidY = y;
				}
			}
		}

		if (minSolidY == Integer.MAX_VALUE) {
			return new TemplateFootprints(FootprintField.EMPTY, FootprintField.EMPTY);
		}

		boolean[] layer0 = new boolean[area];
		boolean[] layer1 = new boolean[area];
		int count0 = 0;
		int count1 = 0;
		for (StructureTemplate.Palette palette : palettes) {
			for (StructureTemplate.StructureBlockInfo info : palette.blocks()) {
				if (isIgnored(info.state())) {
					continue;
				}
				BlockPos pos = info.pos();
				int x = pos.getX();
				int y = pos.getY();
				int z = pos.getZ();
				if (x < 0 || x >= sizeX || z < 0 || z >= sizeZ) {
					continue;
				}
				int idx = z * sizeX + x;
				if (y == minSolidY && !layer0[idx]) {
					layer0[idx] = true;
					count0++;
				} else if (y == minSolidY + 1 && !layer1[idx]) {
					layer1[idx] = true;
					count1++;
				}
			}
		}

		// Handle templates where a tiny sub-floor dip sits 1 block below the main floor
		// (e.g. desert_farm_2 or campsite_default_chest_9).
		if (count1 > count0 * 2 && count1 >= 12) {
			for (int i = 0; i < area; i++) {
				layer0[i] |= layer1[i];
			}
		}

		FootprintField baseField = FootprintField.fromOccupied(sizeX, sizeZ, layer0);
		FootprintField allField = FootprintField.fromOccupied(sizeX, sizeZ, allOccupied);
		return new TemplateFootprints(baseField, allField);
	}

	private static boolean isIgnored(BlockState state) {
		return state.isAir()
				|| state.is(Blocks.STRUCTURE_VOID)
				|| state.is(Blocks.JIGSAW)
				|| state.is(Blocks.STRUCTURE_BLOCK);
	}
}
