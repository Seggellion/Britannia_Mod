package com.seggellion.britannia_mod.client.appliance;

import com.seggellion.britannia_mod.appliance.ApplianceCorrectedGeometry;
import com.seggellion.britannia_mod.appliance.ApplianceRenderData;
import com.seggellion.britannia_mod.block.entity.AdaptiveRoofBlockEntity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;

/** Immutable cell meshes in the ordinary lit terrain pipeline, with an optional original floor/roof. */
public final class ApplianceFragmentBakedModel implements BakedModel {
    private static final ChunkRenderTypeSet SOLID = ChunkRenderTypeSet.of(RenderType.solid());
    private static final ModelProperty<ModelData> UNDERLAY_DATA = new ModelProperty<>();
    private static final ModelProperty<BlockPos> UV_ORIGIN = new ModelProperty<>();
    private static final ModelProperty<List<Integer>> ARCH_LIGHT = new ModelProperty<>();
    private static final List<Integer> NO_ARCH_LIGHT = List.of(0,0,0);
    private static final int MAX_CACHE_ENTRIES = 1024;
    private static final int MAX_CACHE_QUADS = 65_536;
    private final LinkedHashMap<PieceKey, List<BakedQuad>> cache = new LinkedHashMap<>(16, .75f, true);
    private int cachedQuads;
    @Nullable private final BakedModel legacy;
    private final Map<String, TextureAtlasSprite> materials;
    private final ItemTransforms transforms;
    private final ItemOverrides overrides;
    private final double masonryScale;
    private final int uvPeriod;

    ApplianceFragmentBakedModel(@Nullable BakedModel legacy,
            Map<String, TextureAtlasSprite> materials, ItemTransforms transforms, ItemOverrides overrides) {
        this(legacy,materials,transforms,overrides,1);
    }
    ApplianceFragmentBakedModel(@Nullable BakedModel legacy,
            Map<String, TextureAtlasSprite> materials, ItemTransforms transforms, ItemOverrides overrides,double masonryScale) {
        this.legacy = legacy;
        this.materials = materials;
        this.transforms = transforms;
        this.overrides = overrides;
        this.masonryScale=masonryScale;this.uvPeriod=ApplianceMasonryUV.period(masonryScale);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
        return getQuads(state, side, random, ModelData.EMPTY, null);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side,
            RandomSource random, ModelData data, @Nullable RenderType layer) {
        ApplianceRenderData fragment = data.get(ApplianceRenderData.PROPERTY);
        if (fragment == null) return legacy == null ? List.of()
                : legacy.getQuads(state, side, random, data, layer);
        List<BakedQuad> result = new ArrayList<>();
        BakedModel underlay = underlay(fragment);
        ModelData underlayData = underlayData(fragment, data);
        if (underlay != null && (layer == null
                || underlay.getRenderTypes(fragment.underlay(), random, underlayData).contains(layer))) {
            // Retain the original directional buckets, UVs, rotations and layer selection.
            result.addAll(underlay.getQuads(fragment.underlay(), side, random, underlayData, layer));
        }
        if (side == null && (layer == null || layer == RenderType.solid())) {
            BlockPos p=data.get(UV_ORIGIN);if(p==null)p=BlockPos.ZERO;
            BlockPos phase=new BlockPos(Math.floorMod(p.getX(),uvPeriod),Math.floorMod(p.getY(),uvPeriod),Math.floorMod(p.getZ(),uvPeriod));
            List<Integer> archLight=data.get(ARCH_LIGHT);if(archLight==null)archLight=NO_ARCH_LIGHT;
            for (String id : fragment.pieces()) result.addAll(pieceQuads(id, fragment.facing(),phase,archLight));
        }
        return List.copyOf(result);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ApplianceRenderData fragment = data.get(ApplianceRenderData.PROPERTY);
        if (fragment == null) return legacy == null ? data : legacy.getModelData(level, pos, state, data);
        BakedModel underlay = underlay(fragment);
        ModelData original = roofData(fragment);
        if (underlay != null) {
            original = underlay.getModelData(level, pos, fragment.underlay(), original);
            // A wrapper may derive another ModelData. Keep the recognized texture explicit.
            ResourceLocation bottom = roofData(fragment).get(AdaptiveRoofBlockEntity.BOTTOM_TEXTURE_MODEL_PROPERTY);
            if (bottom != null) original = original.derive()
                    .with(AdaptiveRoofBlockEntity.BOTTOM_TEXTURE_MODEL_PROPERTY, bottom).build();
        }
        List<Integer> archLight=NO_ARCH_LIGHT;
        if(fragment.pieces().stream().anyMatch(id->id.startsWith("p7_"))){
            var lights=new ArrayList<Integer>();
            for(int y=0;y<3;y++)lights.add(LevelRenderer.getLightColor(level,archLightSample(pos,fragment.facing(),y+.5)));
            archLight=List.copyOf(lights);
        }
        return data.derive().with(UNDERLAY_DATA, original).with(UV_ORIGIN,pos.immutable()).with(ARCH_LIGHT,archLight).build();
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        ApplianceRenderData fragment = data.get(ApplianceRenderData.PROPERTY);
        if (fragment == null) return legacy == null ? ChunkRenderTypeSet.none()
                : legacy.getRenderTypes(state, random, data);
        BakedModel underlay = underlay(fragment);
        ChunkRenderTypeSet masonry = fragment.pieces().isEmpty() ? ChunkRenderTypeSet.none() : SOLID;
        return underlay == null ? masonry : ChunkRenderTypeSet.union(masonry,
                underlay.getRenderTypes(fragment.underlay(), random, underlayData(fragment, data)));
    }

    @Nullable
    private BakedModel underlay(ApplianceRenderData fragment) {
        if (fragment.underlay() == null || fragment.underlay().isAir()) return null;
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(fragment.underlay());
        // Invalid recursive descriptors must not recurse through chunk compilation.
        return model == this || model instanceof ApplianceFragmentBakedModel ? null : model;
    }

    private static ModelData underlayData(ApplianceRenderData fragment, ModelData data) {
        ModelData resolved = data.get(UNDERLAY_DATA);
        return resolved == null ? roofData(fragment) : resolved;
    }

    private static ModelData roofData(ApplianceRenderData fragment) {
        CompoundTag payload = fragment.roofData();
        if (payload != null && payload.contains("BottomTexture", Tag.TAG_STRING)) {
            ResourceLocation texture = ResourceLocation.tryParse(payload.getString("BottomTexture"));
            if (texture != null) return ModelData.of(AdaptiveRoofBlockEntity.BOTTOM_TEXTURE_MODEL_PROPERTY, texture);
        }
        return ModelData.EMPTY;
    }

    private List<BakedQuad> pieceQuads(String id, Direction facing,BlockPos origin,List<Integer> archLight) {
        boolean physicalUV=id.startsWith("p4_")||id.startsWith("p5_")||id.startsWith("p6_")||id.startsWith("p7_");
        double maxY=ApplianceCorrectedGeometry.maximumLocalY(id);
        if(!id.startsWith("p7_"))archLight=NO_ARCH_LIGHT;
        PieceKey key = new PieceKey(id, facing,physicalUV?origin:BlockPos.ZERO,archLight);
        synchronized (cache) {
            List<BakedQuad> found = cache.get(key);
            if (found != null) return found;
        }
        if (!ApplianceCorrectedGeometry.pieceIds().contains(id)) return List.of();
        List<BakedQuad> built = new ArrayList<>();
        for (ApplianceCorrectedGeometry.Face face : ApplianceCorrectedGeometry.piece(id).faces()) {
            if(physicalUV&&!face.texture().equals("polish_arch")){
                double[][] xyz=new double[4][3];
                int turns=switch(facing){case EAST->1;case SOUTH->2;case WEST->3;default->0;};
                for(int i=0;i<4;i++){var v=face.vertices().get(i);double x=v.x(),z=v.z();for(int t=0;t<turns;t++){double next=1-z;z=x;x=next;}xyz[i]=new double[]{x,v.y(),z};}
                double[] n=normal(xyz);if(n==null)continue;
                double scale=face.texture().equals("polish_stone")||face.texture().equals("polish_inner")?masonryScale:1;
                for(double[][] quad:ApplianceMasonryUV.map(xyz,n,origin.getX(),origin.getY(),origin.getZ(),scale)){
                    List<ApplianceCorrectedGeometry.Vertex> vs=new ArrayList<>();for(double[] v:quad)vs.add(new ApplianceCorrectedGeometry.Vertex(v[0],v[1],v[2],v[3],v[4]));
                    BakedQuad baked=bakeFace(new ApplianceCorrectedGeometry.Face(face.texture(),vs,face.shade()),Direction.NORTH,maxY,true,0);if(baked!=null)built.add(baked);
                }
                continue;
            }
            // Coplanar cut-stone arch faces span support-hosted and ordinary cells.
            // Host-cell AO is invalid for those overhanging vertices: it creates a
            // rectangular bright patch unrelated to the continuous masonry surface.
            boolean ao=!(id.startsWith("p7_")&&face.texture().equals("polish_arch"));
            // Native flat lighting also samples the host cell. Supply the actual
            // exterior face's world light, without an emissive/full-bright constant.
            double centerY=face.vertices().stream().mapToDouble(ApplianceCorrectedGeometry.Vertex::y).average().orElse(0);
            int light=ao?0:archLight.get((int)Math.floor(centerY));
            BakedQuad quad = bakeFace(face, facing,maxY,ao,light);
            if (quad != null) built.add(quad);
        }
        List<BakedQuad> immutable = List.copyOf(built);
        if (immutable.size() > MAX_CACHE_QUADS) return immutable;
        synchronized (cache) {
            List<BakedQuad> raced = cache.get(key);
            if (raced != null) return raced;
            while (!cache.isEmpty() && (cache.size() >= MAX_CACHE_ENTRIES
                    || cachedQuads + immutable.size() > MAX_CACHE_QUADS)) {
                var iterator = cache.entrySet().iterator();
                cachedQuads -= iterator.next().getValue().size();
                iterator.remove();
            }
            cache.put(key, immutable);
            cachedQuads += immutable.size();
        }
        return immutable;
    }

    @Nullable
    private BakedQuad bakeFace(ApplianceCorrectedGeometry.Face face, Direction facing,double maxY,boolean ambientOcclusion,int light) {
        if (face.vertices().size() != 4 || facing.getAxis().isVertical()) return null;
        TextureAtlasSprite sprite = materials.get(face.texture().replaceFirst("^#", ""));
        if (sprite == null) return null;
        double[][] vertices = new double[4][3];
        int turns = switch (facing) { case EAST -> 1; case SOUTH -> 2; case WEST -> 3; default -> 0; };
        for (int i = 0; i < 4; i++) {
            var v = face.vertices().get(i);
            if (!local(v.x()) || !localY(v.y(),maxY) || !local(v.z())
                    || !Double.isFinite(v.u()) || !Double.isFinite(v.v())) return null;
            double x = v.x(), z = v.z();
            for (int n = 0; n < turns; n++) { double nextX = 1 - z; z = x; x = nextX; }
            vertices[i] = new double[]{x, v.y(), z};
        }
        double[] normal = normal(vertices);
        if (normal == null) return null;
        QuadBakingVertexConsumer builder = new QuadBakingVertexConsumer();
        builder.setSprite(sprite);
        builder.setTintIndex(-1);
        builder.setDirection(Direction.getNearest((float)normal[0], (float)normal[1], (float)normal[2]));
        builder.setShade(face.shade());
        builder.setHasAmbientOcclusion(ambientOcclusion);
        double centerU = 0, centerV = 0;
        for (var v : face.vertices()) { centerU += v.u() / 4; centerV += v.v() / 4; }
        float shrink = sprite.uvShrinkRatio();
        for (int i = 0; i < 4; i++) {
            var v = face.vertices().get(i);
            // Match vanilla's small inward UV contraction to avoid atlas-neighbor bleed.
            float u = (float)((v.u() + (centerU-v.u())*shrink) / 16);
            float textureV = (float)((v.v() + (centerV-v.v())*shrink) / 16);
            builder.addVertex((float)vertices[i][0], (float)vertices[i][1], (float)vertices[i][2])
                    .setColor(255, 255, 255, 255)
                    .setUv(sprite.getU(u), sprite.getV(textureV))
                    .setUv2(light&0xffff,(light>>>16)&0xffff)
                    .setNormal((float)normal[0], (float)normal[1], (float)normal[2]);
        }
        return builder.bakeQuad();
    }

    private static boolean local(double value) {
        return Double.isFinite(value) && value >= -1e-7 && value <= 1 + 1e-7;
    }
    static boolean localY(double value,double maximum){
        return Double.isFinite(value)&&value>=-1e-7&&value<=maximum+1e-7;
    }
    static BlockPos archLightSample(BlockPos host,Direction facing,double centerY){
        // Every authored polish_arch face lies on local front z=.25. A normal
        // step samples outside the masonry; Y follows the actual overhang row.
        return host.above((int)Math.floor(centerY)).relative(facing);
    }

    @Nullable
    private static double[] normal(double[][] v) {
        // Clipping can yield a triangle represented by a repeated fourth vertex.
        for (int i = 1; i < 3; i++) {
            double ax = v[i][0]-v[0][0], ay = v[i][1]-v[0][1], az = v[i][2]-v[0][2];
            double bx = v[i+1][0]-v[0][0], by = v[i+1][1]-v[0][1], bz = v[i+1][2]-v[0][2];
            double x = ay*bz-az*by, y = az*bx-ax*bz, z = ax*by-ay*bx;
            double length = Math.sqrt(x*x+y*y+z*z);
            if (length > 1e-10) return new double[]{x/length, y/length, z/length};
        }
        return null;
    }

    @Override public boolean useAmbientOcclusion() { return true; }
    @Override public boolean isGui3d() { return true; }
    @Override public boolean usesBlockLight() { return true; }
    @Override public boolean isCustomRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleIcon() { return materials.get("particle"); }
    @Override public ItemTransforms getTransforms() { return transforms; }
    @Override public ItemOverrides getOverrides() { return overrides; }

    private record PieceKey(String id, Direction facing,BlockPos uvPhase,List<Integer> archLight) {}
}
