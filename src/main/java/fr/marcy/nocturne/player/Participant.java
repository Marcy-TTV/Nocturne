package fr.marcy.nocturne.player;
import fr.marcy.nocturne.role.Camp;
import fr.marcy.nocturne.role.RoleId;
import java.util.Objects;
import java.util.UUID;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Collections;
/** Session identity is the UUID; presentation never owns the rule state. */
public final class Participant {
    private final UUID id;
    private String name;
    private RoleId initialRole;
    private RoleId role;
    private Camp activeCamp;
    private RoleId borrowedPower;
    private int borrowedPowerExpiresAtNight;
    private boolean infected, foxPowerAvailable = true;
    private boolean alive=true,ready=false,connected=true,lifePotion=true,deathPotion=true;
    private UUID lover;
    private final Set<UUID> lovers = new LinkedHashSet<>();
    private int votesCast;
    private boolean powersActive = true, idiotRevealed;
    private int resistedWolfAttacks;
    private boolean charmed, judgePowerAvailable = true;
    private int sectarianGroup;
    public Participant(UUID id,String name) { this.id=id; this.name=name; }
    public UUID id(){ return id; }
    public String name(){ return name; }
    public RoleId initialRole(){ return initialRole; }
    public RoleId role(){ return role; }
    public Camp activeCamp(){ return activeCamp; }
    public boolean wolfAligned(){ return activeCamp == Camp.WOLVES; }
    public boolean infected(){ return infected; }
    public RoleId powerRole(){ return powersActive ? borrowedPower == null ? role : borrowedPower : null; }
    public boolean foxPowerAvailable(){ return foxPowerAvailable; }
    public boolean alive(){ return alive; }
    public boolean ready(){ return ready; }
    public boolean connected(){ return connected; }
    public boolean lifePotion(){ return lifePotion; }
    public boolean deathPotion(){ return deathPotion; }
    public UUID lover(){ return lover; }
    public Set<UUID> lovers(){ return Collections.unmodifiableSet(lovers); }
    public int votesCast(){ return votesCast; }
    public boolean powersActive(){ return powersActive; }
    public boolean idiotRevealed(){ return idiotRevealed; }
    public int resistedWolfAttacks(){ return resistedWolfAttacks; }
    public boolean charmed(){ return charmed; }
    public int sectarianGroup(){ return sectarianGroup; }
    public boolean judgePowerAvailable(){ return judgePowerAvailable; }
    public void charm(){ charmed=true; }
    /** Public table membership belongs to the person, never to their current card. */
    public void assignSectarianGroup(int value){
        if(value != 1 && value != 2) throw new IllegalArgumentException("Le groupe doit valoir 1 ou 2.");
        if(sectarianGroup != 0 && sectarianGroup != value)
            throw new IllegalStateException("Le groupe reste stable jusqu'au retour au lobby.");
        sectarianGroup=value;
    }
    public void consumeJudgePower(){ judgePowerAvailable=false; }
    public void suppressPowers(){ powersActive=false; }
    public void revealIdiot(){ idiotRevealed=true; }
    public void resistWolfAttack(){ resistedWolfAttacks++; }
    public void ready(boolean value){ready=value;}
    public void connected(boolean value){connected=value;}
    public void name(String value){name=value;}
    /** Initial deal; existing Classic personal state is deliberately left unchanged. */
    public void assign(RoleId value){
        initialRole=value;role=value;activeCamp=value == null ? null : value.camp();infected=false;
        clearBorrowedPower();
    }
    /** Infection is personal: neither a new card nor power suppression removes it. */
    public void infect(){requireAssigned();infected=true;activeCamp=Camp.WOLVES;}
    /** A card's voluntary conversion is distinct from infection. */
    public void joinWolves(){requireAssigned();activeCamp=Camp.WOLVES;}
    /** Acquire a fresh card, keeping personal effects and any existing power suppression. */
    public void replaceRole(RoleId value){
        Objects.requireNonNull(value, "role");
        requireAssigned();
        role=value;activeCamp=infected ? Camp.WOLVES : value.camp();
        lifePotion=true;deathPotion=true;foxPowerAvailable=true;judgePowerAvailable=true;idiotRevealed=false;resistedWolfAttacks=0;
        clearBorrowedPower();
    }
    /** The absolute night number marks the start of the night when this loan expires. */
    public void borrowPower(RoleId value,int expiresAtNight){
        Objects.requireNonNull(value, "powerRole");
        if(expiresAtNight < 1) throw new IllegalArgumentException("L’échéance doit être une nuit positive.");
        requireAssigned();
        borrowedPower=value;borrowedPowerExpiresAtNight=expiresAtNight;
        lifePotion=true;deathPotion=true;foxPowerAvailable=true;judgePowerAvailable=true;resistedWolfAttacks=0;
    }
    public void expireBorrowedPower(int night){
        if(night < 0) throw new IllegalArgumentException("Le numéro de nuit ne peut pas être négatif.");
        if(borrowedPower != null && night >= borrowedPowerExpiresAtNight) clearBorrowedPower();
    }
    public void exhaustFoxPower(){foxPowerAvailable=false;}
    private void clearBorrowedPower(){borrowedPower=null;borrowedPowerExpiresAtNight=0;}
    private void requireAssigned(){
        if(role == null) throw new IllegalStateException("Aucune carte n’est attribuée.");
    }
    public void die(){alive=false;}
    public void link(UUID value){
        if(value==null){lover=null;lovers.clear();return;}
        if(id.equals(value))throw new IllegalArgumentException("Un lien amoureux nécessite une autre personne.");
        if(lover==null)lover=value;
        lovers.add(value);
    }
    public void consumeLife(){lifePotion=false;}
    public void consumeDeath(){deathPotion=false;}
    public void recordVote(){votesCast++;}
    public void reset(){initialRole=null;role=null;activeCamp=null;infected=false;clearBorrowedPower();
        alive=true;ready=false;lifePotion=true;deathPotion=true;foxPowerAvailable=true;lover=null;lovers.clear();votesCast=0;
        powersActive=true;idiotRevealed=false;resistedWolfAttacks=0;charmed=false;sectarianGroup=0;judgePowerAvailable=true;}
}
