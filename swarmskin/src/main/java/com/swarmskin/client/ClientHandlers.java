package com.swarmskin.client;

import com.swarmskin.Net;
import com.swarmskin.State;
import com.swarmskin.SwarmSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.PlayerEntity;

/** Todo lo que el cliente hace al recibir paquetes del servidor. */
public class ClientHandlers {

    public static void onState(Net.S2CState m) {
        if (m.form == State.HUMAN) {
            SwarmSkin.CLIENT.remove(m.id);
        } else {
            State s = new State();
            s.form = m.form;
            s.blockId = m.blockId;
            s.mobId = m.mobId;
            s.mobTag = m.tag;
            SwarmSkin.CLIENT.put(m.id, s);
        }
        ClientEvents.MOBS.remove(m.id); // se vuelve a crear con el nuevo mob

        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            PlayerEntity p = mc.level.getPlayerByUUID(m.id);
            if (p != null) {
                p.refreshDimensions();
            }
        }
    }

    public static void onEffect(Net.S2CEffect m) {
        SwarmRenderer.Swarm sw = ClientEvents.SWARMS.get(m.id);
        if (sw != null) {
            sw.fly(m.fx - m.tx, m.fy - m.ty, m.fz - m.tz);
        }
    }
}
