package com.swarmskin;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.CompoundNBT;

/** Estado de transformacion de un jugador (se guarda por UUID, en servidor y en cliente por separado). */
public class State {
    public static final int HUMAN = 0, SWARM = 1, BLOCK = 2, MOB = 3, CLIMB = 4;

    public int form = HUMAN;
    public int blockId = 0;
    public String mobId = "";
    public CompoundNBT mobTag = new CompoundNBT();

    private static final String[] STRIP = {
            "Pos", "Motion", "Rotation", "UUID", "UUIDMost", "UUIDLeast", "Passengers", "Brain", "Attributes",
            "ActiveEffects", "Leash", "Tags", "Owner", "OwnerUUID", "HurtBy", "CustomName", "Inventory",
            "Offers", "Items", "Gossips", "Air", "Fire", "FallDistance", "Health", "HurtTime", "DeathTime"
    };

    /** Copia del NBT de un mob sin los datos pesados o que no hacen falta para dibujarlo (color, variante, equipo...). */
    public static CompoundNBT snapshot(Entity e) {
        CompoundNBT tag = new CompoundNBT();
        try {
            e.saveWithoutId(tag);
        } catch (Exception ex) {
            return new CompoundNBT();
        }
        for (String k : STRIP) {
            tag.remove(k);
        }
        return tag;
    }
}
