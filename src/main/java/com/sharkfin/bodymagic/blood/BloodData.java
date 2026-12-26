package com.sharkfin.bodymagic.blood;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.sharkfin.bodymagic.BodyMagic;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

/** ワールドに保存するプレイヤーごとの血の情報 */
public record BloodData(int blood, int style, int changes) {
    private static final Codec<BloodData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("blood").forGetter(BloodData::blood),
            Codec.INT.fieldOf("style").forGetter(BloodData::style),
            Codec.INT.fieldOf("changes").forGetter(BloodData::changes)
    ).apply(i, BloodData::new));

    public static final AttachmentType<BloodData> TYPE = AttachmentRegistry.create(BodyMagic.id("blood"),
            b -> b.persistent(CODEC).copyOnDeath().initializer(() -> new BloodData(100, 0, 0)));

    public BloodData withBlood(int v) {
        return new BloodData(Math.max(0, Math.min(100, v)), style, changes);
    }
}
