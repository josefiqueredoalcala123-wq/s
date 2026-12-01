package com.swarmskin;

import net.minecraft.entity.EntitySize;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.Pose;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

public class CommonEvents {

    /** Cambia la hitbox del jugador segun su forma (cubo, bloque, slime, mob). */
    @SubscribeEvent
    public void onSize(EntityEvent.Size e) {
        if (!(e.getEntity() instanceof PlayerEntity)) {
            return;
        }
        PlayerEntity p = (PlayerEntity) e.getEntity();
        if (p.level == null) {
            return;
        }
        // Sin el mod en el servidor, una hitbox distinta solo causaria tirones: se desactiva.
        if (p.level.isClientSide && !SwarmSkin.serverPresent) {
            return;
        }
        State s = SwarmSkin.get(p);
        if (s == null || s.form == State.HUMAN) {
            return;
        }

        float w = -1.0F;
        float h = -1.0F;
        switch (s.form) {
            case State.SWARM:
                if (e.getPose() == Pose.CROUCHING) { // agacharse = cubo de un bloque
                    w = 0.9F;
                    h = 0.9F;
                }
                break;
            case State.BLOCK:
                w = 0.98F;
                h = 0.98F;
                break;
            case State.CLIMB:
                w = 0.6F;
                h = 0.6F;
                break;
            case State.MOB: {
                EntityType<?> t = ForgeRegistries.ENTITIES.getValue(new ResourceLocation(s.mobId));
                if (t != null) {
                    EntitySize d = t.getDimensions();
                    w = d.width;
                    h = d.height;
                }
                break;
            }
            default:
                break;
        }
        if (w > 0.0F) {
            e.setNewSize(EntitySize.scalable(w, h));
            e.setNewEyeHeight(h * 0.85F);
        }
    }
}
