package com.seggellion.britannia_mod.cannon.tree;

import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Explicit operator attestation for historical trees. Preview alone never records provenance. */
public final class CannonTreeCommands {
    private record Preview(UUID token,ServerLevel level,CannonTree tree,long expires){}
    private final Map<UUID,Preview> pending=new HashMap<>();
    @SubscribeEvent public void commands(RegisterCommandsEvent event){
        event.getDispatcher().register(Commands.literal("cannon_tree").requires(s->s.hasPermission(2))
            .then(Commands.literal("inspect").then(Commands.argument("root",BlockPosArgument.blockPos()).executes(c->{
                var player=c.getSource().getPlayerOrException();var tree=inspect(player.serverLevel(),BlockPosArgument.getBlockPos(c,"root"));
                if(tree==null||tree.members().keySet().stream().anyMatch(p->!CannonTreeAuthorization.cell(player.serverLevel(),player,p))){c.getSource().sendFailure(Component.literal("Tree refused: unsupported, ambiguous, protected, oversized or unloaded."));return 0;}
                pending.entrySet().removeIf(e->e.getValue().expires<System.nanoTime());if(pending.size()>=128)pending.clear();
                var preview=new Preview(UUID.randomUUID(),player.serverLevel(),tree,System.nanoTime()+60_000_000_000L);pending.put(player.getUUID(),preview);
                c.getSource().sendSuccess(()->Component.literal("Attest this historical tree only after checking it is not construction: "+tree.woodCount()+" wood, "+tree.leafCount()+" leaves, "+tree.yield()+" kindling. Within 60 seconds: /cannon_tree mark "+preview.token),false);return 1;
            })))
            .then(Commands.literal("mark").then(Commands.argument("confirmation",UuidArgument.uuid()).executes(c->{
                var player=c.getSource().getPlayerOrException();var preview=pending.remove(player.getUUID());
                if(preview==null||!preview.token.equals(UuidArgument.getUuid(c,"confirmation"))||preview.level!=player.serverLevel()||preview.expires<System.nanoTime()
                        ||!preview.tree.equals(inspectAgain(player.serverLevel(),preview.tree))
                        ||preview.tree.members().keySet().stream().anyMatch(p->!CannonTreeAuthorization.cell(player.serverLevel(),player,p))
                        ||!CannonTreeProvenance.record(player.serverLevel(),preview.tree)){
                    c.getSource().sendFailure(Component.literal("Tree marking refused; inspect again. No protection is bypassed."));return 0;
                }
                c.getSource().sendSuccess(()->Component.literal("Historical tree recorded for cannon impacts: "+preview.tree.id()),true);return 1;
            }))));
    }
    private static CannonTree inspectAgain(ServerLevel level,CannonTree tree){
        var current=inspect(level,tree.root());return current==null?null:new CannonTree(tree.id(),current.root(),current.members());
    }
    public static CannonTree inspect(ServerLevel level,BlockPos root){
        var todo=new ArrayDeque<BlockPos>();var seen=new HashSet<BlockPos>();var members=new HashMap<BlockPos,BlockState>();todo.add(root);
        while(!todo.isEmpty()){
            var p=todo.remove();if(!seen.add(p))continue;
            if(level.isOutsideBuildHeight(p)||!level.getWorldBorder().isWithinBounds(p)||level.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)==null)return null;
            var state=level.getBlockState(p);if(!CannonTree.wood(state)&&!CannonTree.leaf(state))continue;
            if(Math.pow(p.getX()-root.getX(),2)+Math.pow(p.getZ()-root.getZ(),2)>CannonTree.RADIUS*CannonTree.RADIUS||p.getY()<root.getY()||p.getY()-root.getY()>CannonTree.HEIGHT)return null;
            members.put(p.immutable(),state);if(members.size()>CannonTree.MAX_WOOD+CannonTree.MAX_LEAVES)return null;
            todo.addAll(CannonTree.neighbors(p));
        }
        try{var tree=new CannonTree(UUID.randomUUID(),root,members);return CannonTreeImpact.isolated(level,tree)?tree:null;}catch(IllegalArgumentException invalid){return null;}
    }
}
