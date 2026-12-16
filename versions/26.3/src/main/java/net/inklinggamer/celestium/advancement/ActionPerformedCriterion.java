package net.inklinggamer.celestium.advancement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.advancements.triggers.SimpleCriterionTrigger;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public final class ActionPerformedCriterion extends SimpleCriterionTrigger<ActionPerformedCriterion.Conditions> {
    public void trigger(ServerPlayer player, Identifier action) {
        this.trigger(player, conditions -> conditions.matches(action));
    }

    @Override
    public Codec<Conditions> codec() {
        return Conditions.CODEC;
    }

    public record Conditions(Optional<Holder<LootItemCondition>> player, Identifier action) implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<Conditions> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                LootItemCondition.CODEC.optionalFieldOf("player").forGetter(Conditions::player),
                Identifier.CODEC.fieldOf("action").forGetter(Conditions::action)
        ).apply(instance, Conditions::new));

        public boolean matches(Identifier action) {
            return this.action.equals(action);
        }

        @Override
        public Optional<Holder<LootItemCondition>> player() {
            return this.player;
        }
    }
}
