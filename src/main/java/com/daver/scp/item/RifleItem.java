package com.daver.scp.item;

import com.daver.scp.mission.MissionController;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import java.util.Optional;

/**
 * The squad rifle (M4 carbine, 30 rounds, semi-automatic). The client handles the controls and the first-person model:
 * left click fires, right click aims, R reloads. The server checks the shot, spends the round and works out what it hit.
 */
public class RifleItem extends Item {
	public static final int MAG = 30;

	public RifleItem(Settings settings) { super(settings); }

	@Override
	public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
		return TypedActionResult.pass(user.getStackInHand(hand));   // right click is aiming, done on the client
	}

	private static int ammo(ItemStack stack) {
		var nbt = stack.getOrCreateNbt();
		if (!nbt.contains("ammo")) nbt.putInt("ammo", MAG);
		return nbt.getInt("ammo");
	}

	/** A new magazine. The client plays the reload animation; firing is blocked until it is done. */
	public static void reload(ServerPlayerEntity sp) {
		ItemStack stack = sp.getMainHandStack();
		if (!stack.isOf(ModItems.RIFLE) || ammo(stack) >= MAG) return;
		stack.getOrCreateNbt().putInt("ammo", MAG);
		sp.getItemCooldownManager().set(stack.getItem(), 48);
		sp.getServerWorld().playSound(null, sp.getBlockPos(), SoundEvent.of(new Identifier("scp_recovery", "reload")), SoundCategory.PLAYERS, 0.9f, 1.0f);
		MissionController.rifleEvent(sp, "reload");
	}

	/** One shot. Aimed shots go exactly where the red dot is; shots from the hip spread a little. */
	public static void fire(ServerPlayerEntity user, boolean aimed) {
		ItemStack stack = user.getMainHandStack();
		if (!stack.isOf(ModItems.RIFLE)) return;
		int ammo = ammo(stack);
		if (ammo <= 0 || user.getItemCooldownManager().isCoolingDown(stack.getItem())) return;
		stack.getOrCreateNbt().putInt("ammo", ammo - 1);
		user.getItemCooldownManager().set(stack.getItem(), 2);
		com.daver.scp.mission.MissionNet.ui(user, "kick", "", aimed ? 14 : 22, 0);
		ServerWorld sw = user.getServerWorld();
		Vec3d eye = user.getEyePos();
		Vec3d dir = user.getRotationVec(1.0f);
		if (!aimed) {
			double sp = Math.toRadians(1.4);
			dir = dir.add((sw.random.nextDouble() - 0.5) * 2 * sp, (sw.random.nextDouble() - 0.5) * 2 * sp, (sw.random.nextDouble() - 0.5) * 2 * sp).normalize();
		}
		Vec3d end = eye.add(dir.multiply(80));
		sw.playSound(null, user.getBlockPos(), SoundEvent.of(new Identifier("scp_recovery", "rifle_shot")), SoundCategory.PLAYERS, 1.6f, 1.0f);
		// where the bullet lands: chips of the block it hits, and a puff of snow dust
		var bh = sw.raycast(new net.minecraft.world.RaycastContext(eye, end, net.minecraft.world.RaycastContext.ShapeType.COLLIDER, net.minecraft.world.RaycastContext.FluidHandling.NONE, user));
		Vec3d stop = end;
		if (bh.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) {
			Vec3d hp = bh.getPos(); stop = hp;
			var st = sw.getBlockState(bh.getBlockPos());
			sw.spawnParticles(new net.minecraft.particle.BlockStateParticleEffect(ParticleTypes.BLOCK, st), hp.x, hp.y, hp.z, 14, 0.12, 0.12, 0.12, 0.25);
			sw.spawnParticles(ParticleTypes.POOF, hp.x, hp.y, hp.z, 3, 0.1, 0.1, 0.1, 0.02);
		}
		// nearest tagged target on the line of fire, in front of whatever block stopped the bullet
		ArmorStandEntity best = null; double bestD = stop.squaredDistanceTo(eye) + 0.01;
		for (Entity e : sw.getEntitiesByClass(ArmorStandEntity.class, new Box(eye, end).expand(3), s -> s.getCommandTags().contains("scp_target"))) {
			Optional<Vec3d> hit = e.getBoundingBox().expand(0.25).raycast(eye, end);
			if (hit.isPresent()) {
				double d = hit.get().squaredDistanceTo(eye);
				if (d < bestD) { bestD = d; best = (ArmorStandEntity) e; }
			}
		}
		if (best != null) {
			sw.spawnParticles(ParticleTypes.CRIT, best.getX(), best.getEyeY(), best.getZ(), 12, 0.2, 0.2, 0.2, 0.2);
			sw.playSound(null, best.getBlockPos(), SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), SoundCategory.PLAYERS, 1.2f, 1.4f);
			best.discard();
			MissionController.rifleEvent(user, "hit");
		}
	}
}
