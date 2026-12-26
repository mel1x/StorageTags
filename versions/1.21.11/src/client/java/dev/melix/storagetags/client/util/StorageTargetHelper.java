package dev.melix.storagetags.client.util;

import dev.melix.storagetags.client.render.TagShapeRenderer;
import net.minecraft.block.AbstractChestBlock;
import net.minecraft.block.BarrelBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.EnderChestBlock;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.LidOpenable;
import net.minecraft.block.enums.ChestType;
import net.minecraft.inventory.Inventory;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

public final class StorageTargetHelper {
    private StorageTargetHelper() {
    }

    public static boolean isStorageBlock(World world, BlockPos pos, BlockState state) {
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
        BlockEntity be = world.getBlockEntity(pos);
        return be instanceof Inventory;
    }

    public static BlockPos canonicalPos(World world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.contains(ChestBlock.CHEST_TYPE)) {
            ChestType type = state.get(ChestBlock.CHEST_TYPE);
            if (type == ChestType.RIGHT) {
                Direction facing = state.get(ChestBlock.FACING);
                BlockPos other = pos.offset(facing.rotateYCounterclockwise());
                BlockState otherState = world.getBlockState(other);
                if (otherState.getBlock() == state.getBlock()
                        && otherState.contains(ChestBlock.CHEST_TYPE)
                        && otherState.get(ChestBlock.CHEST_TYPE) == ChestType.LEFT) {
                    return other.toImmutable();
                }
            }
        }
        return pos.toImmutable();
    }

    public static BlockPos getSecondaryPos(World world, BlockPos canonicalPos, BlockState state) {
        if (state.getBlock() instanceof ChestBlock && state.contains(ChestBlock.CHEST_TYPE)) {
            ChestType type = state.get(ChestBlock.CHEST_TYPE);
            if (type == ChestType.LEFT) {
                Direction facing = state.get(ChestBlock.FACING);
                BlockPos other = canonicalPos.offset(facing.rotateYClockwise());
                BlockState otherState = world.getBlockState(other);
                if (otherState.getBlock() == state.getBlock()
                        && otherState.contains(ChestBlock.CHEST_TYPE)
                        && otherState.get(ChestBlock.CHEST_TYPE) == ChestType.RIGHT) {
                    return other.toImmutable();
                }
            }
        }
        return null;
    }

    public static TagPlacement resolvePlacement(World world, BlockPos pos, BlockState state, float partialTick,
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
            frontOffset = 7.0F / 16.0F;
            rightEdge = 7.0F / 16.0F;
            topEdge = 14.0F / 16.0F - 0.5F;
            if (rotateWithLid) {
                float openness = resolveChestOpenness(world, pos, state, partialTick);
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
            frontOffset = 0.5F;
            rightEdge = 0.5F;
            topEdge = 0.5F;
        }

        float tagHalfW = tagWidth * 0.5F;
        float tagHalfH = (tagWidth * TagShapeRenderer.GRID_H / (float) TagShapeRenderer.GRID_W) * 0.5F;
        float margin = isChest ? 0.020F : 0.032F;

        float localX = rightEdge - margin - tagHalfW;
        float localY = topEdge - margin - tagHalfH;
        float localZ = frontOffset + 0.0015F;

        Direction renderFront = front.getAxis().isHorizontal() ? front : Direction.SOUTH;
        float yawDegrees = switch (renderFront) {
            case SOUTH -> 0.0F;
            case EAST -> 90.0F;
            case NORTH -> 180.0F;
            case WEST -> 270.0F;
            default -> 0.0F;
        };

        BlockPos lightPos = pos.offset(renderFront);
        return new TagPlacement(renderFront, yawDegrees, localX, localY, localZ,
                hasLid, lidPivotY, lidPivotZ, lidOpenAngle, lightPos);
    }

    private static Direction resolveFrontFacing(BlockState state) {
        if (state.contains(Properties.HORIZONTAL_FACING)) {
            return state.get(Properties.HORIZONTAL_FACING);
        }
        if (state.contains(Properties.FACING)) {
            return state.get(Properties.FACING);
        }
        return Direction.SOUTH;
    }

    private static float resolveChestOpenness(World world, BlockPos pos, BlockState state, float partialTick) {
        BlockEntity be = world.getBlockEntity(pos);
        float open = 0.0F;
        if (be instanceof LidOpenable lid) {
            open = lid.getAnimationProgress(partialTick);
        }
        BlockPos otherPos = getSecondaryPos(world, pos, state);
        if (otherPos != null) {
            BlockEntity otherBe = world.getBlockEntity(otherPos);
            if (otherBe instanceof LidOpenable otherLid) {
                open = Math.max(open, otherLid.getAnimationProgress(partialTick));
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
