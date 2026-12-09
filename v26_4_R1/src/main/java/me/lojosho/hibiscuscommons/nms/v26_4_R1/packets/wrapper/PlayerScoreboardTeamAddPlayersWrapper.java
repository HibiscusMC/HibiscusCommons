package me.lojosho.hibiscuscommons.nms.v26_4_R1.packets.wrapper;

import me.lojosho.hibiscuscommons.packets.PacketType;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.scoreboard.CraftScoreboard;
import org.bukkit.entity.Player;

import java.util.ArrayList;

public class PlayerScoreboardTeamAddPlayersWrapper extends PlayerScoreboardTeamWrapper {

    public PlayerScoreboardTeamAddPlayersWrapper(Player player, String name) {
        super(player, name);
    }

    @Override
    public PacketType getType() {
        return PacketType.PLAYER_SCOREBOARD_HIDE_USERNAME;
    }

    @Override
    public Object toNativePacket() {
        PlayerTeam team = new PlayerTeam(((CraftScoreboard) Bukkit.getScoreboardManager().getMainScoreboard()).getHandle(), name);

        team.setNameTagVisibility(Team.Visibility.NEVER);

        return ClientboundSetPlayerTeamPacket.createMultiplePlayerPacket(team, new ArrayList<String>() {{
            add(name);
        }}, ClientboundSetPlayerTeamPacket.Action.ADD);
    }
}
