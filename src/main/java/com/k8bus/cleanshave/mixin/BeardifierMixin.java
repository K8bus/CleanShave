package com.k8bus.cleanshave.mixin;

import com.k8bus.cleanshave.FootprintField;
import com.k8bus.cleanshave.PieceFootprint;
import com.k8bus.cleanshave.StructureFootprintCache;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Beardifier.class)
public abstract class BeardifierMixin {
	@Shadow
	@Final
	public static Beardifier EMPTY;

	@Shadow
	@Final
	private List<Beardifier.Rigid> pieces;

	@Shadow
	@Final
	private List<JigsawJunction> junctions;

	@Shadow
	@Final
	private @Nullable BoundingBox affectedBox;

	@Shadow
	private static BoundingBox includeBoundingBox(@Nullable BoundingBox target, BoundingBox box) {
		throw new AssertionError();
	}

	@Shadow
	private static double getBuryContribution(double dx, double dy, double dz) {
		throw new AssertionError();
	}

	@Shadow
	private static double getBeardContribution(int dx, int dy, int dz, int dyToGround) {
		throw new AssertionError();
	}

	@Unique
	private PieceFootprint @Nullable [] cleanshave$footprints;

	@Inject(method = "forStructuresInChunk", at = @At("HEAD"), cancellable = true)
	private static void cleanshave$forStructuresInChunk(
			StructureManager structureManager,
			ChunkPos chunkPos,
			CallbackInfoReturnable<Beardifier> cir
	) {
		List<StructureStart> starts = structureManager.startsForStructure(
				chunkPos,
				structure -> structure.terrainAdaptation() != TerrainAdjustment.NONE
		);
		if (starts.isEmpty()) {
			cir.setReturnValue(EMPTY);
			return;
		}

		int minChunkX = chunkPos.getMinBlockX();
		int minChunkZ = chunkPos.getMinBlockZ();
		List<Beardifier.Rigid> rigidPieces = new ArrayList<>();
		List<PieceFootprint> footprints = new ArrayList<>();
		List<JigsawJunction> jigsawJunctions = new ArrayList<>();
		BoundingBox affected = null;
		boolean hasAnyFootprint = false;

		for (StructureStart start : starts) {
			TerrainAdjustment adjustment = start.getStructure().terrainAdaptation();
			for (StructurePiece piece : start.getPieces()) {
				if (!piece.isCloseToChunk(chunkPos, Beardifier.BEARD_KERNEL_RADIUS)) {
					continue;
				}
				if (piece instanceof PoolElementStructurePiece poolPiece) {
					if (poolPiece.getElement().getProjection() == StructureTemplatePool.Projection.RIGID) {
						PieceFootprint footprint = StructureFootprintCache.resolve(poolPiece, adjustment);
						if (footprint == null || !footprint.isEmpty()) {
							rigidPieces.add(new Beardifier.Rigid(
									poolPiece.getBoundingBox(),
									adjustment,
									poolPiece.getGroundLevelDelta()
							));
							footprints.add(footprint);
							if (footprint != null) {
								hasAnyFootprint = true;
							}
							affected = includeBoundingBox(
									affected,
									footprint != null ? footprint.tightWorldBox() : piece.getBoundingBox()
							);
						}
					}

					for (JigsawJunction junction : poolPiece.getJunctions()) {
						int sourceX = junction.getSourceX();
						int sourceZ = junction.getSourceZ();
						if (sourceX > minChunkX - Beardifier.BEARD_KERNEL_RADIUS
								&& sourceZ > minChunkZ - Beardifier.BEARD_KERNEL_RADIUS
								&& sourceX < minChunkX + 15 + Beardifier.BEARD_KERNEL_RADIUS
								&& sourceZ < minChunkZ + 15 + Beardifier.BEARD_KERNEL_RADIUS) {
							jigsawJunctions.add(junction);
							BoundingBox junctionBox = new BoundingBox(new BlockPos(sourceX, junction.getSourceGroundY(), sourceZ));
							affected = includeBoundingBox(affected, junctionBox);
						}
					}
				} else {
					PieceFootprint footprint = StructureFootprintCache.resolve(piece, adjustment);
					if (footprint != null && footprint.isEmpty()) {
						continue;
					}
					rigidPieces.add(new Beardifier.Rigid(piece.getBoundingBox(), adjustment, 0));
					footprints.add(footprint);
					if (footprint != null) {
						hasAnyFootprint = true;
					}
					affected = includeBoundingBox(
							affected,
							footprint != null ? footprint.tightWorldBox() : piece.getBoundingBox()
					);
				}
			}
		}

		if (affected == null) {
			cir.setReturnValue(EMPTY);
			return;
		}

		BoundingBox inflated = affected.inflatedBy(24);
		Beardifier beardifier = new Beardifier(List.copyOf(rigidPieces), List.copyOf(jigsawJunctions), inflated);
		if (hasAnyFootprint) {
			((BeardifierMixin) (Object) beardifier).cleanshave$footprints = footprints.toArray(new PieceFootprint[0]);
		}
		cir.setReturnValue(beardifier);
	}

	@Inject(method = "compute", at = @At("HEAD"), cancellable = true)
	private void cleanshave$compute(DensityFunction.FunctionContext context, CallbackInfoReturnable<Double> cir) {
		PieceFootprint[] footprints = this.cleanshave$footprints;
		if (footprints == null) {
			return;
		}

		int x = context.blockX();
		int y = context.blockY();
		int z = context.blockZ();
		if (this.affectedBox != null && !this.affectedBox.isInside(x, y, z)) {
			cir.setReturnValue(0.0);
			return;
		}

		double value = 0.0;
		int pieceCount = this.pieces.size();
		for (int i = 0; i < pieceCount; i++) {
			Beardifier.Rigid rigid = this.pieces.get(i);
			BoundingBox box = rigid.box();
			PieceFootprint footprint = footprints[i];

			int dx;
			int dz;
			if (footprint != null) {
				int packed = footprint.lookupPacked(x, z);
				dx = FootprintField.unpackDx(packed);
				dz = FootprintField.unpackDz(packed);
				if (dx >= FootprintField.MAX_DIST || dz >= FootprintField.MAX_DIST) {
					continue;
				}
			} else {
				dx = Math.max(0, Math.max(box.minX() - x, x - box.maxX()));
				dz = Math.max(0, Math.max(box.minZ() - z, z - box.maxZ()));
			}

			int groundY = box.minY() + rigid.groundLevelDelta();
			int dyToGround = y - groundY;
			TerrainAdjustment adjustment = rigid.terrainAdjustment();
			int dy = switch (adjustment) {
				case NONE -> 0;
				case BURY, BEARD_THIN -> dyToGround;
				case BEARD_BOX -> Math.max(0, Math.max(groundY - y, y - box.maxY()));
				case ENCAPSULATE -> Math.max(0, Math.max(box.minY() - y, y - box.maxY()));
			};

			value += switch (adjustment) {
				case NONE -> 0.0;
				case BURY -> getBuryContribution(dx, dy / 2.0, dz);
				case BEARD_THIN, BEARD_BOX -> getBeardContribution(dx, dy, dz, dyToGround) * 0.8;
				case ENCAPSULATE -> getBuryContribution(dx / 2.0, dy / 2.0, dz / 2.0) * 0.8;
			};
		}

		for (JigsawJunction junction : this.junctions) {
			int dx = x - junction.getSourceX();
			int dy = y - junction.getSourceGroundY();
			int dz = z - junction.getSourceZ();
			value += getBeardContribution(dx, dy, dz, dy) * 0.4;
		}

		cir.setReturnValue(value);
	}
}
