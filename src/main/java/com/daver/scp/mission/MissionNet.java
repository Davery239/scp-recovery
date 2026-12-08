package com.daver.scp.mission;

import com.daver.scp.ScpMod;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/** The two message types between the mission (server side) and the screen/keys (client side). */
public final class MissionNet {
	/** Server to client: show something. kind, text, a, b. */
	public static final Identifier UI = new Identifier(ScpMod.MOD_ID, "ui");
	/** Client to server: input. kind, value. */
	public static final Identifier IN = new Identifier(ScpMod.MOD_ID, "in");

	private MissionNet() {}

	public static void ui(ServerPlayerEntity p, String kind, String text, int a, int b) {
		if (p == null) return;
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeString(kind);
		buf.writeString(text);
		buf.writeInt(a);
		buf.writeInt(b);
		try { ServerPlayNetworking.send(p, UI, buf); } catch (Exception ex) { ScpMod.LOGGER.warn("ui send failed: {}", ex.toString()); }
	}

	public static void registerServer() {
		ServerPlayNetworking.registerGlobalReceiver(IN, (server, player, handler, buf, sender) -> {
			String kind = buf.readString();
			int v = buf.readInt();
			server.execute(() -> {
				if (kind.equals("rifle_fire")) com.daver.scp.item.RifleItem.fire(player, v == 1);
				else if (kind.equals("rifle_reload")) com.daver.scp.item.RifleItem.reload(player);
				else MissionController.onInput(player, kind, v);
			});
		});
	}
}
