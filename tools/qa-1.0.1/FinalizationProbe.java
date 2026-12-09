package probe;

import fr.marcy.nocturne.game.*;
import fr.marcy.nocturne.game.GameEvent;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.gui.GuiMenu;
import fr.marcy.nocturne.presentation.*;
import fr.marcy.nocturne.role.RoleId;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.plugin.java.JavaPlugin;

/** Isolated technical fixture. Role assignment/time acceleration are fixture APIs; choices and F/punch are network input. */
public final class FinalizationProbe extends JavaPlugin {
    private GameController controller;
    private final List<GameEvent> events = new ArrayList<>();
    private final List<Player> players = new ArrayList<>();
    private int stage, polls, settle, command;
    private String sent;
    private boolean launched, packCast;
    private final boolean d06Only = Boolean.getBoolean("nocturne.qa.d06Only");
    private ActionToken last;
    private UUID id(int n) { return players.get(n - 1).getUniqueId(); }
    private Player p(int n) { return players.get(n - 1); }
    @Override public void onEnable() {
        var plugin = Bukkit.getPluginManager().getPlugin("Nocturne");
        check(plugin.getPluginMeta().getVersion().equals("1.0.1"), "version");
        try { var f=plugin.getClass().getDeclaredField("controller"); f.setAccessible(true); controller=(GameController)f.get(plugin); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        controller.connectedClients(id -> Bukkit.getPlayer(id) != null);
        controller.connectedTestEvents(events::add);
        Bukkit.getPluginManager().registerEvents(new org.bukkit.event.Listener() {
            @org.bukkit.event.EventHandler(priority=org.bukkit.event.EventPriority.MONITOR)
            public void click(org.bukkit.event.inventory.InventoryClickEvent e) {
                event("CLICK_RECEIVED player="+e.getWhoClicked().getName()+" slot="+e.getRawSlot()+" type="+e.getClick()+" phase="+controller.session().phase()+" token="+controller.session().token());
            }
            @org.bukkit.event.EventHandler(priority=org.bukkit.event.EventPriority.MONITOR)
            public void swap(org.bukkit.event.player.PlayerSwapHandItemsEvent e) {
                event("SWAP_RECEIVED player="+e.getPlayer().getName()+" cancelled="+e.isCancelled()+" mode="+e.getPlayer().getGameMode()+" phase="+controller.session().phase()+" turn="+controller.session().turn());
            }
        }, this);
        Bukkit.getScheduler().runTaskTimer(this, task -> {
            try { tick(); } catch (Exception | AssertionError e) {
                event("FAILED stage="+stage+" "+e); e.printStackTrace(); task.cancel(); Bukkit.shutdown();
            }
        }, 20, 4);
        event("VERSION_OK");
        try { event("PROTOCOL_ACTIONS "+Arrays.toString(Class.forName("net.minecraft.network.protocol.game.ServerboundPlayerActionPacket$Action").getEnumConstants())); }
        catch (ClassNotFoundException e) { throw new IllegalStateException(e); }
    }
    private void tick() throws Exception {
        check(++polls < 1800, "timeout");
        if (players.isEmpty()) {
            if (Bukkit.getOnlinePlayers().size() != 8) return;
            for (int i=1;i<=8;i++) players.add(Objects.requireNonNull(Bukkit.getPlayerExact("QA"+String.format(Locale.ROOT,"%02d",i))));
            p(1).addAttachment(this,"nocturne.admin",true);
            for (var player:players) controller.join(player);
        }
        if (!launched) {
            if (++settle < 15) return;
            if (d06Only) { controller.session().leaveLobby(id(7)); controller.session().leaveLobby(id(8)); stage=20; }
            launch(d06Only); launched=true; return;
        }
        var g=controller.session();
        if (stage>=20) { d06(g); return; }
        if (stage==0 && g.phase()==GamePhase.DAY_DISCUSSION) {
            check(g.mayor().equals(id(3)),"captain");
            if (g.townCrier().isEmpty()) { click(3,"appoint:"+id(5)); return; }
            check(g.townCrier().orElseThrow().equals(id(5)),"appointment");
            check(g.variantChoices(id(5)).isEmpty(),"event on appointment day");
            event("APPOINTMENT_OK"); stage=1; sent=null;
        }
        if (stage==1 && g.turn()==NightTurn.GYPSY && g.phase()==GamePhase.NIGHT_ACTIONS) {
            click(1,g.variantChoices(id(1)).getFirst().id().startsWith("question:")?"question:0":"medium:"+id(3)); return;
        }
        if (stage==1 && g.night()==2 && g.phase()==GamePhase.DAWN) {
            check(g.spiritismCardsRemaining()==4,"deck consumed");
            if (!g.variantChoices(id(4)).isEmpty()) { click(4,"spirit:answer"); return; }
            if (!g.variantChoices(id(3)).isEmpty()) { click(3,"spirit:relay"); return; }
            check(events.stream().filter(e->e.key().equals("spirit-public")).count()==1,"single relay");
            check(events.stream().filter(e->e.key().equals("spirit-answer")).allMatch(e->Set.of(id(3),id(4)).contains(e.recipient())),"answer audience");
            event("SPIRITISM_OK private_answer=true public_relay=1 groups_left=4"); stage=2; sent=null;
        }
        if (stage==2 && g.phase()==GamePhase.DAY_DISCUSSION) {
            if (g.activeNocturneEvent().isEmpty()) { click(5,g.variantChoices(id(5)).getFirst().id()); return; }
            check(g.variantChoices(id(5)).isEmpty(),"second event");
            event("EVENT_OK active="+g.activeNocturneEvent().orElseThrow()); stage=3; sent=null;
        }
        if (stage==3 && g.night()==3 && g.phase()==GamePhase.DAWN) {
            check(g.activeNocturneEvent().isEmpty(),"event expiry");
            event("VARIANTS_OK expired=true real_clicks=6");
            controller.forceStop();
            controller.session().leaveLobby(id(7)); controller.session().leaveLobby(id(8));
            launch(true); stage=20; settle=0; return;
        }
        drive(g); g.tick(); controller.flush();
    }
    private void launch(boolean d06) throws Exception {
        var fixed=new LinkedHashMap<UUID,RoleId>();
        for(int i=1;i<=(d06?6:8);i++)fixed.put(id(i),i==1?(d06?RoleId.LITTLE_GIRL:RoleId.GYPSY):i==2?RoleId.WEREWOLF:RoleId.VILLAGER);
        var counts=new EnumMap<RoleId,Integer>(RoleId.class);fixed.values().forEach(r->counts.merge(r,1,Integer::sum));
        fixed.keySet().forEach(id->controller.session().ready(id,true));
        var timers=new HashMap<>(GameRules.defaults().timers());timers.replaceAll((key,value)->1);
        for(String key:List.of("gypsy","dawn","day-discussion","pack","mayor-election"))timers.put(key,60);
        var rules=new GameRules(timers,6,60,true,false,false,false,false,RuleProfile.THIERCELIEUX,false).withNocturneVariants(!d06);
        if(d06) {
            var profile=p(2).getPlayerProfile(); var textures=profile.getTextures();
            textures.setSkin(java.net.URI.create("https://textures.minecraft.net/texture/"+"a".repeat(64)).toURL());
            profile.setTextures(textures);p(2).setPlayerProfile(profile);
            controller.startConnectedLittleGirlRecipe(p(1),fixed.keySet(),rules,counts,fixed,101);
        } else controller.startConnectedTest(p(1),fixed.keySet(),rules,counts,fixed,101);
        last=null;packCast=false;sent=null;
        event("STARTED mode="+(d06?"D06_TECHNICAL_NOT_HUMAN":"VARIANTS"));
    }
    private void drive(GameSession g) {
        if(!g.token().equals(last)){last=g.token();packCast=false;}
        if(g.phase()==GamePhase.NIGHT_ACTIONS && g.turn()==NightTurn.PACK && !packCast) {
            packCast=true;
            if(stage==0 && g.participants().get(id(4)).alive())check(controller.submit(p(2),ActionType.PACK_VOTE,List.of(id(4)),g.token()),"first death");
        }
        if(g.phase()==GamePhase.MAYOR_ELECTION) {
            for(var person:g.alive()) if(g.availableActions(person.id()).contains(ActionType.VOTE))
                controller.submit(Bukkit.getPlayer(person.id()),ActionType.VOTE,List.of(id(3)),g.token());
        }
    }
    private void click(int who,String key) {
        String marker=stage+":"+key;
        if(marker.equals(sent))return;
        controller.menu().actions(p(who));
        check(p(who).getOpenInventory().getTopInventory().getHolder() instanceof GuiMenu,"menu");
        var menu=(GuiMenu)p(who).getOpenInventory().getTopInventory().getHolder();
        Integer slot=menu.botSlot(key);check(slot!=null,"missing control "+key);
        sent=marker;event("CLICK {\"id\":\"qa-"+(++command)+"\",\"name\":\""+p(who).getName()+"\",\"title\":\""+menu.title()+"\",\"slot\":"+slot+"}");
    }
    @SuppressWarnings("unchecked") private List<Display> displays() throws Exception {
        var a=GameController.class.getDeclaredField("littleGirlScene");a.setAccessible(true);
        var scene=a.get(controller);var b=PaperLittleGirlScene.class.getDeclaredField("displays");b.setAccessible(true);
        return List.copyOf((List<Display>)b.get(scene));
    }
    private void d06(GameSession g) throws Exception {
        if(stage==20) {
            if(g.phase()!=GamePhase.NIGHT_ACTIONS||g.turn()!=NightTurn.PACK){g.tick();controller.flush();return;}
            // Fixture changes only seat directions; real look input below still traverses the network.
            Location girl=p(1).getEyeLocation(),wolf=p(2).getEyeLocation();
            event("D06_STATE girl="+girl+" mode="+p(1).getGameMode()+" inventory="+p(1).getOpenInventory().getType());
            event("AIM {\"name\":\"QA01\",\"x\":"+wolf.getX()+",\"y\":"+wolf.getY()+",\"z\":"+wolf.getZ()+"}");
            stage=21;settle=0;return;
        }
        if(stage==21) {
            if(++settle<4)return;
            event("LOOK_RECEIVED eye="+p(1).getEyeLocation());
            event("SWAP {\"name\":\"QA01\"}");stage=22;settle=0;return;
        }
        if(stage==22) {
            if(displays().isEmpty()){check(++settle<20,"F did not open");return;}
            var list=displays();
            check(list.size()==3,"expected textured optical fragment, got "+list.size());
            var clue=list.stream().filter(d->d instanceof ItemDisplay i&&i.getItemStack().getType()==Material.ENDER_EYE).findFirst().orElseThrow();
            for(var player:players) for(var display:list) {
                boolean expected=display==clue?player==p(2):player==p(1);
                check(player.canSee(display)==expected,"display audience "+player.getName());
            }
            event("AUDIENCE {\"clue\":"+clue.getEntityId()+",\"fragment\":"+list.stream().filter(d->d!=clue).map(Entity::getEntityId).toList()+"}");
            controller.pauseResume(p(1));check(displays().isEmpty(),"pause cleanup");
            check(g.phase()==GamePhase.PAUSED,"paused");
            controller.pauseResume(p(1)); stage=23;settle=0;return;
        }
        if(stage==23) {
            if(++settle<3)return;
            check(displays().size()==3,"pause redraw");
            event("D06_PAUSE_OK");stage=24;settle=0;return;
        }
        if(stage==24) {
            if(!displays().isEmpty()){check(++settle<35,"40 tick expiry");return;}
            event("SWAP {\"name\":\"QA01\"}");stage=25;settle=0;return;
        }
        if(stage==25) {
            if(++settle<5)return;
            check(displays().isEmpty(),"same wake rearmed");event("D06_EXPIRY_OK single_use=true");
            // Next wake through real engine transitions; no reset of the D06 object.
            stage=26;return;
        }
        if(stage==26) {
            if(g.night()!=2||g.phase()!=GamePhase.NIGHT_ACTIONS||g.turn()!=NightTurn.PACK){drive(g);g.tick();controller.flush();return;}
            event("SWAP {\"name\":\"QA01\"}");stage=27;settle=0;return;
        }
        if(stage==27) {
            if(displays().isEmpty()){check(++settle<20,"next wake refused");return;}
            var clue=displays().stream().filter(d->d instanceof ItemDisplay i&&i.getItemStack().getType()==Material.ENDER_EYE).findFirst().orElseThrow();
            var at=clue.getLocation();event("AIM {\"name\":\"QA02\",\"x\":"+at.getX()+",\"y\":"+at.getY()+",\"z\":"+at.getZ()+"}");
            stage=28;settle=0;return;
        }
        if(stage==28) {
            if(++settle<3)return;
            event("PUNCH {\"name\":\"QA02\"}");stage=29;settle=0;return;
        }
        if(stage==29) {
            if(g.phase()==GamePhase.NIGHT_ACTIONS&&g.turn()==NightTurn.PACK){check(++settle<10,"network discovery");return;}
            check(!g.participants().get(id(1)).alive(),"girl not killed");
            check(g.participants().get(id(4)).alive(),"unselected villager killed");
            check(displays().isEmpty(),"discovery cleanup");event("D06_DISCOVERY_OK network_punch=true");
            controller.forceStop();check(controller.lobby(),"lobby");check(displays().isEmpty(),"lobby cleanup");
            check(!new fr.marcy.nocturne.role.RoleRegistry(RuleProfile.THIERCELIEUX).playable(RoleId.LITTLE_GIRL),"D06 ordinary lock");
            event("PASSED variants="+!d06Only+" D06=technical clients=8 human_collective=false");stage=30;Bukkit.shutdown();
        }
    }
    private void check(boolean valid,String message){if(!valid)throw new IllegalStateException(message);}
    private void event(String value){getLogger().info("QA101 "+value);}
}
