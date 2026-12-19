package com.k8bus.cleanshave;

import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * World-positioned footprint for a placed {@code StructurePiece}.
 * Supports a single template piece or the union of child templates from a {@code ListPoolElement}.
 */
public final class PieceFootprint {
	public static final PieceFootprint EMPTY = new PieceFootprint(new Entry[0], null);

	public record Entry(BoundingBox box, Rotation rotation, FootprintField field) {
		int lookupPacked(int worldX, int worldZ) {
			int dx = worldX - this.box.minX();
			int dz = worldZ - this.box.minZ();
			int localX;
			int localZ;
			switch (this.rotation) {
				case NONE -> {
					localX = dx;
					localZ = dz;
				}
				case CLOCKWISE_90 -> {
					localX = dz;
					localZ = (this.field.sizeZ - 1) - dx;
				}
				case CLOCKWISE_180 -> {
					localX = (this.field.sizeX - 1) - dx;
					localZ = (this.field.sizeZ - 1) - dz;
				}
				case COUNTERCLOCKWISE_90 -> {
					localX = (this.field.sizeX - 1) - dz;
					localZ = dx;
				}
				default -> throw new IllegalStateException("Unexpected rotation: " + this.rotation);
			}
			return this.field.lookupPacked(localX, localZ);
		}
	}

	private final Entry[] entries;
	private final BoundingBox tightWorldBox;

	private PieceFootprint(Entry[] entries, BoundingBox tightWorldBox) {
		this.entries = entries;
		this.tightWorldBox = tightWorldBox;
	}

	public static PieceFootprint of(Entry[] entries) {
		if (entries.length == 0) {
			return EMPTY;
		}
		BoundingBox combined = null;
		for (Entry entry : entries) {
			BoundingBox box = entry.field.tightWorldBox(entry.box, entry.rotation);
			combined = combined == null ? box : new BoundingBox(
					Math.min(combined.minX(), box.minX()),
					Math.min(combined.minY(), box.minY()),
					Math.min(combined.minZ(), box.minZ()),
					Math.max(combined.maxX(), box.maxX()),
					Math.max(combined.maxY(), box.maxY()),
					Math.max(combined.maxZ(), box.maxZ())
			);
		}
		return new PieceFootprint(entries, combined);
	}

	public boolean isEmpty() {
		return this == EMPTY;
	}

	public BoundingBox tightWorldBox() {
		return this.tightWorldBox;
	}

	public int lookupPacked(int worldX, int worldZ) {
		if (this.entries.length == 1) {
			return this.entries[0].lookupPacked(worldX, worldZ);
		}
		int bestPacked = FootprintField.OUT_OF_RANGE_PACKED;
		int bestDistSq = Integer.MAX_VALUE;
		for (Entry entry : this.entries) {
			int packed = entry.lookupPacked(worldX, worldZ);
			if (packed == 0) {
				return 0;
			}
			int dSq = FootprintField.distSq(packed);
			if (dSq < bestDistSq) {
				bestDistSq = dSq;
				bestPacked = packed;
			}
		}
		return bestPacked;
	}
}
