package com.arcana.mod.entity;

import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.vex.VexModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.VexRenderState;
import net.minecraft.resources.Identifier;

// Client only (registered by ArcanamodClient): draws a turret as vanilla's vex, tinted pink so it
// is not mistaken for one.
public class TurretRenderer extends LivingEntityRenderer<Turret, VexRenderState, VexModel> {

    //> LOOK
    // The vex's model, texture and shadow, and the tint.

    // Vanilla vex values
    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/illager/vex.png");
    private static final float SHADOW_RADIUS = 0.3F;
    // Pink, as ARGB
    private static final int TINT = 0xFFFF9ECF;

    public TurretRenderer(EntityRendererProvider.Context context) {
        super(context, new VexModel(context.bakeLayer(ModelLayers.VEX)), SHADOW_RADIUS);
    }

    @Override
    public VexRenderState createRenderState() {
        return new VexRenderState();
    }

    // The vex's own state extraction, without its charging pose.
    @Override
    public void extractRenderState(Turret turret, VexRenderState state, float partialTick) {
        super.extractRenderState(turret, state, partialTick);
        ArmedEntityRenderState.extractArmedEntityRenderState(turret, state, this.itemModelResolver, partialTick);
    }

    @Override
    public Identifier getTextureLocation(VexRenderState state) {
        return TEXTURE;
    }

    @Override
    protected int getModelTint(VexRenderState state) {
        return TINT;
    }

    // Living entities show their name above them unless the renderer says otherwise; a vex does not.
    @Override
    protected boolean shouldShowName(Turret turret, double distanceSquared) {
        return false;
    }
}
