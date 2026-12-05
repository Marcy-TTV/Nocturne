package fr.marcy.nocturne.player;
import fr.marcy.nocturne.role.RoleId;
import java.util.UUID;
/** Session identity is the UUID; presentation never owns the rule state. */
public final class Participant {
    private final UUID id;
    private String name;
    private RoleId role;
    private boolean alive=true,ready=false,connected=true,lifePotion=true,deathPotion=true;
    private UUID lover;
    private int votesCast;
    private boolean powersActive = true, idiotRevealed;
    private int resistedWolfAttacks;
    public Participant(UUID id,String name) { this.id=id; this.name=name; }
    public UUID id(){ return id; }
    public String name(){ return name; }
    public RoleId role(){ return role; }
    public boolean alive(){ return alive; }
    public boolean ready(){ return ready; }
    public boolean connected(){ return connected; }
    public boolean lifePotion(){ return lifePotion; }
    public boolean deathPotion(){ return deathPotion; }
    public UUID lover(){ return lover; }
    public int votesCast(){ return votesCast; }
    public boolean powersActive(){ return powersActive; }
    public boolean idiotRevealed(){ return idiotRevealed; }
    public int resistedWolfAttacks(){ return resistedWolfAttacks; }
    public void suppressPowers(){ powersActive=false; }
    public void revealIdiot(){ idiotRevealed=true; }
    public void resistWolfAttack(){ resistedWolfAttacks++; }
    public void ready(boolean value){ready=value;}
    public void connected(boolean value){connected=value;}
    public void name(String value){name=value;}
    public void assign(RoleId value){role=value;}
    public void die(){alive=false;}
    public void link(UUID value){lover=value;}
    public void consumeLife(){lifePotion=false;}
    public void consumeDeath(){deathPotion=false;}
    public void recordVote(){votesCast++;}
    public void reset(){role=null;alive=true;ready=false;lifePotion=true;deathPotion=true;lover=null;votesCast=0;
        powersActive=true;idiotRevealed=false;resistedWolfAttacks=0;}
}
