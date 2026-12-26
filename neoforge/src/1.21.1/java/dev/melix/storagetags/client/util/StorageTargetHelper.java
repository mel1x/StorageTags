package dev.melix.storagetags.client.util;

import dev.melix.storagetags.client.render.TagShapeRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;

public final class StorageTargetHelper {
    private StorageTargetHelper() {
    }

    public static boolean isStorageBlock(Level level, BlockPos pos, BlockState state) {
        if (state == null || state.isAir()) {
            return false;
        }
        Block block = state.getBlock();
        if (block instanceof AbstractChestBlock<?>
                || block instanceof EnderChestBlock
                || block instanceof BarrelBlock
                || block instanceof ShulkerBoxBlock) {
            return true;
        }
        BlockEntity be = level.getBlockEntity(pos);
        return be instanceof Container;
    }

    public static BlockPos canonicalPos(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)) {
            ChestType type = state.getValue(ChestBlock.TYPE);
            if (type == ChestType.RIGHT) {
                BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
                BlockState otherState = level.getBlockState(other);
                if (otherState.getBlock() == state.getBlock()
                        && otherState.hasProperty(ChestBlock.TYPE)
                        && otherState.getValue(ChestBlock.TYPE) == ChestType.LEFT) {
                    return other.immutable();
                }
            }
        }
        return pos.immutable();
    }

    public static BlockPos getSecondaryPos(Level level, BlockPos canonicalPos, BlockState state) {
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)) {
            ChestType type = state.getValue(ChestBlock.TYPE);
            if (type == ChestType.LEFT) {
                BlockPos other = canonicalPos.relative(ChestBlock.getConnectedDirection(state));
                BlockState otherState = level.getBlockState(other);
                if (otherState.getBlock() == state.getBlock()
                        && otherState.hasProperty(ChestBlock.TYPE)
                        && otherState.getValue(ChestBlock.TYPE) == ChestType.RIGHT) {
                    return other.immutable();
                }
            }
        }
        return null;
    }

    /**
     * Resolves the placement geometry for a tag in block-local coordinates where
     * {@code (0, 0, 0)} is the center of {@code pos}.
     */
    public static TagPlacement resolvePlacement(Level level, BlockPos pos, BlockState state, float partialTick,
                                                boolean rotateWithLid, float tagWidth) {
        Block block = state.getBlock();
        boolean isChest = block instanceof AbstractChestBlock<?> || block instanceof EnderChestBlock;

        Direction front = resolveFrontFacing(state);
        float frontOffset;
        float rightEdge;
        float topEdge;
        boolean hasLid = false;
        float lidOpenAngle = 0.0F;
        float lidPivotY = 0.0F;
        float lidPivotZ = 0.0F;

        if (isChest) {
            // Standard chest hull: [1/16, 15/16] in X/Z, [0, 14/16] in Y.
            frontOffset = 7.0F / 16.0F;
            rightEdge = 7.0F / 16.0F;
            topEdge = 14.0F / 16.0F - 0.5F;
            if (rotateWithLid) {
                float openness = resolveChestOpenness(level, pos, state, partialTick);
                if (openness > 0.0005F) {
                    hasLid = true;
                    float eased = 1.0F - openness;
                    eased = 1.0F - eased * eased * eased;
                    lidOpenAngle = eased * ((float) Math.PI / 2.0F);
                    lidPivotY = 9.0F / 16.0F - 0.5F;
                    lidPivotZ = -7.0F / 16.0F;
                }
            }
        } else {
            // Full cube containers (barrel, shulker box, hopper, furnace, etc.).
            frontOffset = 0.5F;
            rightEdge = 0.5F;
            topEdge = 0.5F;
        }

        // Always anchor the tag strictly by its top-right corner regardless of scale.
        float tagHalfW = tagWidth * 0.5F;
        float tagHalfH = (tagWidth * TagShapeRenderer.GRID_H / (float) TagShapeRenderer.GRID_W) * 0.5F;
        float marginRight = isChest ? 0.020F : 0.032F;
        float marginTop = isChest ? 0.020F : 0.032F;

        float localX = rightEdge - marginRight - tagHalfW;
        float localY = topEdge - marginTop - tagHalfH;
        float localZ = frontOffset + 0.0015F;

        // For non-horizontal facings (e.g. barrel facing UP/DOWN), fall back to SOUTH for upright orientation
        Direction renderFront = front.getAxis().isHorizontal() ? front : Direction.SOUTH;
        // If facing UP or DOWN, mount on the top/bottom front edge facing horizontally? Better: front face = SOUTH
        // or the horizontal direction toward the block's default front. Keeping upright on horizontal faces is cleanest.
        float yawDegrees = switch (renderFront) {
            case SOUTH -> 0.0F;
            case EAST -> 90.0F;
            case NORTH -> 180.0F;
            case WEST -> 270.0F;
            default -> 0.0F;
        };

        BlockPos lightPos = pos.relative(renderFront);
        return new TagPlacement(
                renderFront,
                yawDegrees,
                localX,
                localY,
                localZ,
                hasLid,
                lidPivotY,
                lidPivotZ,
                lidOpenAngle,
                lightPos
        );
    }

    private static Direction resolveFrontFacing(BlockState state) {
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        if (state.hasProperty(BlockStateProperties.FACING)) {
            return state.getValue(BlockStateProperties.FACING);
        }
        return Direction.SOUTH;
    }

    private static float resolveChestOpenness(Level level, BlockPos pos, BlockState state, float partialTick) {
        BlockEntity be = level.getBlockEntity(pos);
        float open = 0.0F;
        if (be instanceof LidBlockEntity lid) {
            open = lid.getOpenNess(partialTick);
        }
        BlockPos otherPos = getSecondaryPos(level, pos, state);
        if (otherPos != null) {
            BlockEntity otherBe = level.getBlockEntity(otherPos);
            if (otherBe instanceof LidBlockEntity otherLid) {
                open = Math.max(open, otherLid.getOpenNess(partialTick));
            }
        }
        return open;
    }

    public record TagPlacement(
            Direction front,
            float yawDegrees,
            float localX,
            float localY,
            float localZ,
            boolean hasLid,
            float lidPivotY,
            float lidPivotZ,
            float lidOpenAngle,
            BlockPos lightPos
    ) {
    }
}
