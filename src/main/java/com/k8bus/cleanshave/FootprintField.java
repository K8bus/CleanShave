package com.k8bus.cleanshave;

import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Compact, immutable 2D Euclidean distance field for a structure template's
 * occupied footprint in template-local coordinates.
 */
public final class FootprintField {
	public static final int MAX_DIST = 12;
	public static final int PAD = MAX_DIST - 1;
	public static final int OUT_OF_RANGE_PACKED = MAX_DIST | (MAX_DIST << 8);
	public static final FootprintField EMPTY = new FootprintField(0, 0, 0, 0, 0, 0, 0, 0, new short[0]);

	public final int sizeX;
	public final int sizeZ;
	private final int fieldW;
	private final int fieldD;
	private final int minX;
	private final int minZ;
	private final int maxX;
	private final int maxZ;
	private final short[] packedDistances;

	private FootprintField(
			int sizeX,
			int sizeZ,
			int fieldW,
			int fieldD,
			int minX,
			int minZ,
			int maxX,
			int maxZ,
			short[] packedDistances
	) {
		this.sizeX = sizeX;
		this.sizeZ = sizeZ;
		this.fieldW = fieldW;
		this.fieldD = fieldD;
		this.minX = minX;
		this.minZ = minZ;
		this.maxX = maxX;
		this.maxZ = maxZ;
		this.packedDistances = packedDistances;
	}

	public boolean isEmpty() {
		return this == EMPTY;
	}

	public static int unpackDx(int packed) {
		return packed & 0xFF;
	}

	public static int unpackDz(int packed) {
		return (packed >>> 8) & 0xFF;
	}

	public static int distSq(int packed) {
		int dx = unpackDx(packed);
		int dz = unpackDz(packed);
		return dx * dx + dz * dz;
	}

	public int lookupPacked(int localX, int localZ) {
		int fx = localX + PAD;
		int fz = localZ + PAD;
		if (fx < 0 || fx >= this.fieldW || fz < 0 || fz >= this.fieldD) {
			return OUT_OF_RANGE_PACKED;
		}
		return this.packedDistances[fz * this.fieldW + fx] & 0xFFFF;
	}

	public BoundingBox tightWorldBox(BoundingBox pieceBox, Rotation rotation) {
		int minWx = Integer.MAX_VALUE;
		int maxWx = Integer.MIN_VALUE;
		int minWz = Integer.MAX_VALUE;
		int maxWz = Integer.MIN_VALUE;

		int[][] corners = {
				{this.minX, this.minZ},
				{this.maxX, this.minZ},
				{this.minX, this.maxZ},
				{this.maxX, this.maxZ}
		};

		for (int[] corner : corners) {
			int lx = corner[0];
			int lz = corner[1];
			int dx;
			int dz;
			switch (rotation) {
				case NONE -> {
					dx = lx;
					dz = lz;
				}
				case CLOCKWISE_90 -> {
					dx = (this.sizeZ - 1) - lz;
					dz = lx;
				}
				case CLOCKWISE_180 -> {
					dx = (this.sizeX - 1) - lx;
					dz = (this.sizeZ - 1) - lz;
				}
				case COUNTERCLOCKWISE_90 -> {
					dx = lz;
					dz = (this.sizeX - 1) - lx;
				}
				default -> throw new IllegalStateException("Unexpected rotation: " + rotation);
			}
			int wx = pieceBox.minX() + dx;
			int wz = pieceBox.minZ() + dz;
			if (wx < minWx) minWx = wx;
			if (wx > maxWx) maxWx = wx;
			if (wz < minWz) minWz = wz;
			if (wz > maxWz) maxWz = wz;
		}

		return new BoundingBox(minWx, pieceBox.minY(), minWz, maxWx, pieceBox.maxY(), maxWz);
	}

	public static FootprintField fromOccupied(int sizeX, int sizeZ, boolean[] occupied) {
		int minX = Integer.MAX_VALUE;
		int minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxZ = Integer.MIN_VALUE;

		for (int z = 0; z < sizeZ; z++) {
			int row = z * sizeX;
			for (int x = 0; x < sizeX; x++) {
				if (occupied[row + x]) {
					if (x < minX) minX = x;
					if (x > maxX) maxX = x;
					if (z < minZ) minZ = z;
					if (z > maxZ) maxZ = z;
				}
			}
		}

		if (minX == Integer.MAX_VALUE) {
			return EMPTY;
		}

		int fieldW = sizeX + PAD * 2;
		int fieldD = sizeZ + PAD * 2;
		int total = fieldW * fieldD;
		short[] packed = new short[total];
		int[] bestDistSq = new int[total];

		for (int i = 0; i < total; i++) {
			packed[i] = (short) OUT_OF_RANGE_PACKED;
			bestDistSq[i] = Integer.MAX_VALUE;
		}

		for (int z = minZ; z <= maxZ; z++) {
			int row = z * sizeX;
			int fRow = (z + PAD) * fieldW;
			for (int x = minX; x <= maxX; x++) {
				if (!occupied[row + x]) {
					continue;
				}
				int idx = fRow + x + PAD;
				packed[idx] = 0;
				bestDistSq[idx] = 0;

				// Only boundary cells can be the nearest cell for exterior coordinates.
				boolean isBoundary = x == 0 || x == sizeX - 1 || z == 0 || z == sizeZ - 1
						|| !occupied[row + x - 1]
						|| !occupied[row + x + 1]
						|| !occupied[row - sizeX + x]
						|| !occupied[row + sizeX + x];
				if (!isBoundary) {
					continue;
				}

				int centerFx = x + PAD;
				int centerFz = z + PAD;
				for (int oz = -PAD; oz <= PAD; oz++) {
					int fz = centerFz + oz;
					int absDz = oz < 0 ? -oz : oz;
					int dzSq = absDz * absDz;
					int targetRow = fz * fieldW;
					for (int ox = -PAD; ox <= PAD; ox++) {
						int absDx = ox < 0 ? -ox : ox;
						int dSq = absDx * absDx + dzSq;
						if (dSq == 0) {
							continue;
						}
						int targetIdx = targetRow + centerFx + ox;
						if (dSq < bestDistSq[targetIdx]) {
							bestDistSq[targetIdx] = dSq;
							packed[targetIdx] = (short) (absDx | (absDz << 8));
						}
					}
				}
			}
		}

		return new FootprintField(sizeX, sizeZ, fieldW, fieldD, minX, minZ, maxX, maxZ, packed);
	}
}
