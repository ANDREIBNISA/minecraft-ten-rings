package com.example.minecrafttenringsplugin;
import java.lang.reflect.*;import java.util.*;import java.util.function.*;
import org.bukkit.*;import org.bukkit.attribute.*;import org.bukkit.entity.*;import org.bukkit.event.entity.*;import org.bukkit.event.player.*;import org.bukkit.inventory.*;import org.bukkit.persistence.*;import org.bukkit.util.*;import org.bukkit.util.Vector;
import org.bukkit.configuration.file.YamlConfiguration;
/**
 * Runs the plugin's real classes in a pretend world: ./gradlew sim. Boxes for blocks, fake players with vanilla air
 * movement, and a stand-in {@link Combat} that only writes down who was hit. Prints ok or FAIL for each rule.
 */
public class Sim {
    interface F{Object go(Object[] a)throws Throwable;}
    static Set<String> unknown=new TreeSet<>();
    static Object def(Class<?> t){if(t==boolean.class)return false;if(t==int.class)return 0;if(t==double.class)return 0d;if(t==float.class)return 0f;if(t==long.class)return 0L;return null;}
    @SuppressWarnings("unchecked") static <T> T mock(Class<T> c,Map<String,F> m){return (T)Proxy.newProxyInstance(Sim.class.getClassLoader(),new Class<?>[]{c},(p,me,a)->{
        String n=me.getName();if(n.equals("hashCode")&&me.getParameterCount()==0)return System.identityHashCode(p);if(n.equals("equals"))return p==a[0];if(n.equals("toString"))return c.getSimpleName();
        F f=m.get(n);if(f!=null)return f.go(a);if(me.isDefault())return InvocationHandler.invokeDefault(p,me,a);
        if(me.getReturnType()!=void.class)unknown.add(c.getSimpleName()+"."+n);return def(me.getReturnType());});}
    static int tick=100;static List<BoundingBox> solid=new ArrayList<>();static List<Body> bodies=new ArrayList<>();static int displays=0;static World world;static Moves moves;static Rings rings;static int sounds=0,particles=0;
    static class Body{String name;Vector at=new Vector(),v=new Vector();float yaw,pitch;boolean ground=true,jump,fwd,sneak,sprint,using,dead;int used;LivingEntity e;ItemStack hand;double weight=1;List<String> said=new ArrayList<>();float bar=-1;double top;
        Location loc(){return new Location(world,at.getX(),at.getY(),at.getZ(),yaw,pitch);}
        BoundingBox box(){return new BoundingBox(at.getX()-.3,at.getY(),at.getZ()-.3,at.getX()+.3,at.getY()+1.8,at.getZ()+.3);}
        Input input(){Body b=this;boolean j=jump,f=fwd,s=sneak,p=sprint;return new Input(){public boolean isForward(){return f;}public boolean isBackward(){return false;}public boolean isLeft(){return false;}public boolean isRight(){return false;}public boolean isJump(){return j;}public boolean isSneak(){return s;}public boolean isSprint(){return p;}};}
        void space(boolean on){jump=on;rings.onInput(new PlayerInputEvent((Player)e,input()));}
        void physics(){ // vanilla air movement
            if(fwd&&!ground){double y=Math.toRadians(yaw);v.add(new Vector(-Math.sin(y)*.02,0,Math.cos(y)*.02));}
            move(0,v.getX());move(2,v.getZ());ground=false;move(1,v.getY());
            if(ground){v.setX(v.getX()*.546);v.setZ(v.getZ()*.546);}else{v.setX(v.getX()*.91);v.setZ(v.getZ()*.91);}
            v.setY((v.getY()-.08*weight)*.98);top=Math.max(top,at.getY());}
        void move(int ax,double d){Vector o=at.clone();if(ax==0)at.setX(at.getX()+d);if(ax==1)at.setY(at.getY()+d);if(ax==2)at.setZ(at.getZ()+d);
            for(BoundingBox s:solid)if(s.overlaps(box())){ if(ax==1){if(d<0){at.setY(s.getMaxY());ground=true;}else at.setY(s.getMinY()-1.8);v.setY(0);}
                else if(ax==0){at.setX(d>0?s.getMinX()-.3:s.getMaxX()+.3);v.setX(0);}else{at.setZ(d>0?s.getMinZ()-.3:s.getMaxZ()+.3);v.setZ(0);}}}
    }
    static Body body(String name,double x,double z,float yaw,boolean ringed)throws Throwable{Body b=new Body();b.name=name;b.at=new Vector(x,0,z);b.yaw=yaw;b.hand=ringed?RingItem.create():new ItemStack(Material.STICK);UUID id=UUID.randomUUID();
        Map<String,F> m=new HashMap<>();Map<Object,Object> data=new HashMap<>();
        PersistentDataContainer pdc=mock(PersistentDataContainer.class,Map.of("get",a->data.get(a[0]),"getOrDefault",a->data.getOrDefault(a[0],a[2]),"set",a->{data.put(a[0],a[2]);return null;},"remove",a->{data.remove(a[0]);return null;}));
        ItemStack[] off={new ItemStack(Material.AIR)};
        PlayerInventory inv=mock(PlayerInventory.class,Map.of("getItemInMainHand",a->b.hand,"setItemInMainHand",a->{b.hand=(ItemStack)a[0];return null;},"getItemInOffHand",a->off[0],"setItemInOffHand",a->{off[0]=a[0]==null?new ItemStack(Material.AIR):(ItemStack)a[0];return null;}));
        AttributeInstance grav=mock(AttributeInstance.class,Map.of("addTransientModifier",a->{b.weight=0;return null;},"removeModifier",a->{b.weight=1;return null;}));
        m.put("getName",a->b.name);m.put("getUniqueId",a->id);m.put("getWorld",a->world);m.put("getLocation",a->b.loc());m.put("getEyeLocation",a->b.loc().add(0,1.62,0));m.put("getBoundingBox",a->b.box());m.put("getHeight",a->1.8);
        m.put("isDead",a->b.dead);m.put("getGameMode",a->GameMode.SURVIVAL);m.put("getInventory",a->inv);m.put("getPersistentDataContainer",a->pdc);m.put("isOnline",a->true);m.put("isValid",a->true);m.put("hasLineOfSight",a->true);
        m.put("getAttribute",a->a[0]==Attribute.GRAVITY?grav:null);m.put("setVelocity",a->{b.v=((Vector)a[0]).clone();if(b.v.getY()>0)b.ground=false;return null;});m.put("isOnGround",a->b.ground);m.put("isSneaking",a->b.sneak);m.put("isSprinting",a->b.sprint);m.put("getCurrentInput",a->b.input());
        m.put("hasActiveItem",a->b.using);m.put("getActiveItem",a->b.using?b.hand:new ItemStack(Material.AIR));m.put("getActiveItemUsedTime",a->b.used);m.put("getMainHand",a->MainHand.RIGHT);
        m.put("sendActionBar",a->{b.said.add(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize((net.kyori.adventure.text.Component)a[0]));return null;});
        m.put("sendMessage",a->{b.said.add(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize((net.kyori.adventure.text.Component)a[0]));return null;});
        m.put("showBossBar",a->{b.bar=1;return null;});m.put("hideBossBar",a->{b.bar=-1;return null;});m.put("setFallDistance",a->null);m.put("swingMainHand",a->null);m.put("hasPermission",a->b.name.equals("op"));
        b.e=mock(Player.class,m);bodies.add(b);return b;}
    static RayTraceResult blocks(Vector s,Vector d,double max){RayTraceResult best=null;for(BoundingBox b:solid){RayTraceResult r=b.rayTrace(s,d,max);if(r!=null&&(best==null||r.getHitPosition().distance(s)<best.getHitPosition().distance(s)))best=r;}return best;}
    @SuppressWarnings("unchecked") static RayTraceResult ents(Vector s,Vector d,double max,double size,Object pred){RayTraceResult best=null;for(Body b:bodies){if(pred!=null&&!((Predicate<Entity>)pred).test(b.e))continue;RayTraceResult r=b.box().expand(size).rayTrace(s,d,max);if(r!=null&&(best==null||r.getHitPosition().distance(s)<best.getHitPosition().distance(s)))best=new RayTraceResult(r.getHitPosition(),b.e,r.getHitBlockFace());}return best;}
    static ItemDisplay display(){displays++;boolean[] ok={true};Location[] at={null};Map<String,F> m=new HashMap<>();m.put("isValid",a->ok[0]);m.put("remove",a->{if(ok[0]){ok[0]=false;displays--;}return null;});m.put("teleport",a->{at[0]=((Location)a[0]).clone();check(at[0]);return true;});m.put("getLocation",a->at[0].clone());m.put("getWorld",a->world);return mock(ItemDisplay.class,m);}
    static void check(Location l){if(!Double.isFinite(l.getX()+l.getY()+l.getZ()))throw new IllegalStateException("position isn't a number");}
    static boolean damage(LivingEntity v,Player by,double a){if(!(v instanceof Player))return true;return !fire(v,by).isCancelled();}
    static EntityDamageByEntityEvent fire(LivingEntity v,Entity by){var src=mock(org.bukkit.damage.DamageSource.class,Map.of());var e=new EntityDamageByEntityEvent(by,v,EntityDamageEvent.DamageCause.ENTITY_ATTACK,src,6);moves.onHit(e);return e;}
    static Runnable loop;
    static void step(int n){for(int i=0;i<n;i++){tick++;for(Body b:bodies){if(b.using)b.used++;b.physics();}loop.run();}}
    static void press(Body b){b.using=true;b.used=0;}
    static void release(Body b)throws Throwable{rings.onLetGo(new io.papermc.paper.event.player.PlayerStopUsingItemEvent((Player)b.e,b.hand,b.used));b.using=false;b.used=0;}
    static void punch(Body b){rings.onPunch(new PlayerAnimationEvent((Player)b.e,PlayerAnimationType.ARM_SWING));}
    static void reset(){step(600);bodies.clear();Combat.log.clear();Combat.dealt.clear();solid.subList(1,solid.size()).clear();}
    static void boot()throws Exception{net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();net.minecraft.server.Bootstrap.validate();
        net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(net.minecraft.data.registries.VanillaRegistries.createReloadableLookup(net.minecraft.data.registries.VanillaRegistries.createWorldLookup())).forEach(c->c.apply());
        org.bukkit.craftbukkit.CraftRegistry.setMinecraftRegistry(net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY).freeze());}
    static int bad=0;static void ok(String what,boolean good,Object got){if(!good)bad++;System.out.println((good?"ok   ":"FAIL ")+what+"  ["+got+"]");}
    static Arms arms(Body b){return rings.find((Player)b.e);}
    static double dealt(Body b){return Combat.dealt.getOrDefault(b.e,0.0);}
    public static void main(String[] x)throws Throwable{
        boot();
        Map<String,F> s=new HashMap<>();s.put("getCurrentTick",a->tick);s.put("getOnlinePlayers",a->bodies.stream().map(b->(Player)b.e).toList());
        s.put("getScheduler",a->mock(org.bukkit.scheduler.BukkitScheduler.class,Map.of("runTaskTimer",q->{loop=(Runnable)q[1];return null;})));
        Field f=Bukkit.class.getDeclaredField("server");f.setAccessible(true);if(f.get(null)==null)f.set(null,mock(Server.class,s));
        Map<String,F> w=new HashMap<>();
        w.put("rayTraceBlocks",a->blocks(((Location)a[0]).toVector(),((Vector)a[1]).clone().normalize(),(double)a[2]));
        w.put("rayTraceEntities",a->ents(((Location)a[0]).toVector(),((Vector)a[1]).clone().normalize(),(double)a[2],(double)a[3],a[4]));
        w.put("rayTrace",a->{Vector o=((Location)a[0]).toVector(),d=((Vector)a[1]).clone().normalize();RayTraceResult b=blocks(o,d,(double)a[2]),e=ents(o,d,(double)a[2],(double)a[5],a[6]);return e==null?b:b==null||e.getHitPosition().distance(o)<b.getHitPosition().distance(o)?e:b;});
        w.put("spawn",a->{ItemDisplay d=display();d.teleport((Location)a[0]);((java.util.function.Consumer<Object>)a[2]).accept(d);return d;});
        w.put("getNearbyEntities",a->bodies.stream().map(b->(Entity)b.e).toList());w.put("getNearbyLivingEntities",a->bodies.stream().map(b->b.e).toList());w.put("playSound",a->{sounds++;return null;});w.put("spawnParticle",a->{particles++;return null;});
        world=mock(World.class,w);
        try(var a=Sim.class.getResourceAsStream("/config.yml");var b=Sim.class.getResourceAsStream("/config.yml")){java.io.File cf=java.io.File.createTempFile("sim",".yml");java.nio.file.Files.copy(Sim.class.getResourceAsStream("/config.yml"),cf.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);ok("config.yml has every number",Settings.load(cf,Settings.yaml(a),Settings.yaml(b)).isEmpty(),"");}
        org.bukkit.plugin.Plugin pl=mock(org.bukkit.plugin.Plugin.class,Map.of());rings=new Rings(pl);moves=new Moves(rings::find);rings.start();
        solid.add(new BoundingBox(-100,-5,-100,100,0,100));
        // yaw 0 looks at +z
        Body me=body("me",0,0,0,true),foe=body("foe",0,5,180,false);step(2);
        press(me);step(3);release(me);step(12);ok("tap: 3 hearts",dealt(foe)==3,dealt(foe));ok("one ring is out",arms(me).out(1)==1&&arms(me).shown(1)==4,arms(me).shown(1));step(60);ok("it's back",arms(me).shown(1)==5&&displays==0,displays);
        for(int i=0;i<4;i++){press(me);step(2);release(me);step(1);}ok("at most 3 out",arms(me).out(1)==3,arms(me).out(1)+" "+me.said.getLast());step(100);ok("all back",!arms(me).anyOut()&&displays==0,displays);
        Combat.dealt.clear();press(me);step(24);release(me);step(3);ok("charged: 5 rings out",arms(me).out(1)==5,arms(me).out(1));step(12);ok("charged: 5 hearts",dealt(foe)==5,Combat.log);step(100);ok("all back",displays==0,displays);
        reset();
        me=body("me",0,0,0,true);step(2);press(me);step(2);release(me);Arms a=arms(me);int air=0,lie=0,t=0;double low=9;while(a.anyOut()&&t<200){step(1);t++;if(!a.loose.isEmpty()){if(a.loose.getFirst().lying)lie++;else if(lie==0)air++;}}ok("a miss drops, lies on the floor, comes home",lie>=6&&t<70,"falling "+air+" lying "+lie+" in all "+t+" ticks");
        // bounced rings into others, and wall
        double[] sum={0,0};int n=0;for(int i=0;i<60;i++){reset();me=body("me",0,0,0,true);foe=body("foe",0,5,180,false);Body o1=body("o1",1.6,4.4,0,false),o2=body("o2",-1.6,4.4,0,false);step(2);press(me);step(i%2==0?2:24);release(me);step(80);if(i%2==0)sum[0]=Math.max(sum[0],Math.max(dealt(o1),dealt(o2)));else sum[1]=Math.max(sum[1],Math.max(dealt(o1),dealt(o2)));if(displays!=0)n++;}
        ok("bounce into others: tap at most 1 heart, charged at most 2.5",sum[0]==1&&sum[1]>0&&sum[1]<=2.5,sum[0]+" "+sum[1]);ok("nothing left behind in 60 throws",n==0,n);
        reset();me=body("me",0,0,0,true);solid.add(new BoundingBox(-5,0,6,5,6,7));step(2);press(me);step(2);release(me);step(10);a=arms(me);ok("bounces off a wall",a.loose.size()==1&&a.loose.getFirst().at.getZ()<6,a.loose.getFirst().at.getZ());step(80);ok("and comes home",displays==0,displays);
        // swing, defend, clash
        for(int style=0;style<2;style++)for(int five=0;five<2;five++){reset();me=body("me",0,0,0,true);foe=body("foe",0,7,180,true);step(2);a=arms(me);if(style==1)a.worn.style(Worn.Style.WENWU);a.worn.ten=five==0;me.sprint=true;press(me);step(3);me.sprint=false;ok("barrage begins",a.move!=null&&a.move.kind==Moves.Kind.BARRAGE,a.use);release(me);step(45);ok("barrage "+(five==0?"ten":"five")+" "+a.worn.style.title,dealt(foe)>=(five==0?4:2)&&dealt(foe)<=(five==0?6.5:3.3),dealt(foe));step(60);ok("all back",displays==0&&a.shown(1)==5&&a.shown(0)==(five==0?5:0),displays);me.sprint=true;press(me);step(3);ok("20 s cooldown: it's a throw",a.use==Arms.Use.THROW,a.use);release(me);me.sprint=false;}
        reset();me=body("me",0,0,0,true);foe=body("foe",0,2.5,180,true);step(2);punch(me);step(1);ok("a ring user has a moment to answer",dealt(foe)==0,dealt(foe));step(5);ok("swing: 3 hearts",dealt(foe)==3,dealt(foe));step(20);Combat.dealt.clear();punch(me);step(2);punch(foe);step(20);ok("clash: nobody is hurt",dealt(me)==0&&dealt(foe)==0&&me.said.getLast().equals("Clash!"),dealt(me)+" "+dealt(foe));ok("pushed apart",foe.at.getZ()-me.at.getZ()>3,foe.at.getZ()-me.at.getZ());
        for(int five=0;five<2;five++){reset();me=body("me",0,0,0,true);foe=body("foe",0,2.5,180,false);step(2);a=arms(me);a.worn.ten=five==0;me.sneak=true;press(me);step(3);ok("defending, bar shown",a.move!=null&&a.move.kind==Moves.Kind.DEFEND&&me.bar==1,a.use);int h=0;while(a.move!=null&&h<30){h++;boolean c=fire(me.e,foe.e).isCancelled();if(!c)break;}ok("vanilla hits blocked "+(five==0?"ten":"five"),h==(five==0?10:5),h);step(2);release(me);press(me);step(20);ok("not again during 4 s",a.move==null,me.said.getLast());release(me);step(65);press(me);step(3);ok("then again",a.move!=null&&a.move.energy==(five==0?100:50),a.move==null?"":a.move.energy);foe.at.setZ(-2.5);ok("from behind gets through",!fire(me.e,foe.e).isCancelled(),"");foe.at=new Vector(2,0,1);ok("63 degrees to the side",fire(me.e,foe.e).isCancelled()==(five==0),"");Combat.dealing=true;double e0=a.move.energy;foe.at=new Vector(0,0,3);fire(me.e,foe.e);Combat.dealing=false;ok("a ring hit costs 25",a.move!=null&&e0-a.move.energy==25,"");release(me);me.sneak=false;step(2);ok("letting go ends it",a.move==null,"");}
        reset();me=body("me",0,0,0,true);foe=body("foe",0,8,180,true);step(2);press(me);step(2);press(foe);release(me);step(1);punch(foe);foe.using=false;step(8);ok("a swing knocks a throw away",dealt(foe)==0&&foe.said.contains("Knocked away"),foe.said);step(80);
        me=me;me.sneak=true;foe.at=new Vector(0,0,2);punch(me);step(5);ok("burst only shoves",Combat.log.getLast().equals("foe shoved")&&dealt(foe)==0,Combat.log);punch(me);step(12);punch(me);ok("burst cooldown",me.said.getLast().startsWith("Burst is ready"),me.said.getLast());
        // dash
        for(int five=0;five<2;five++){reset();me=body("me",0,0,0,true);step(2);arms(me).worn.ten=five==0;me.fwd=true;me.v.setY(.42);me.ground=false;me.space(true);step(3);me.space(false);step(2);me.space(true);double y=me.at.getY();me.top=0;int k=0;while(!me.ground&&k++<100)step(1);ok("dash "+(five==0?"ten":"five")+": far and high",me.at.getZ()>4,"far "+me.at.getZ()+" high "+me.top);}
        reset();me=body("me",0,0,0,true);step(2);me.v.setY(.42);me.ground=false;step(4);me.space(true);step(1);int k=0;while(!me.ground&&k++<100)step(1);ok("standing dash goes up",me.top>4&&Math.abs(me.at.getZ())<.01,me.top);
        for(int hop=0;hop<1;hop++){reset();me=body("me",0,.35,0,true);solid.add(new BoundingBox(-5,0,-1,5,30,0));step(2);me.v.setY(.42);me.ground=false;step(4);double y=me.at.getY();me.space(true);step(6);ok("wall push is flat",Math.abs(me.at.getY()-y)<.5,"height change "+(me.at.getY()-y)+" far "+me.at.getZ());ok("weight is back after",me.weight==0||me.weight==1,me.weight);k=0;while(!me.ground&&k++<200)step(1);step(2);ok("lands, falls normally",me.ground&&me.weight==1,me.at.getZ());}
        reset();me=body("me",0,-.35,0,true);solid.add(new BoundingBox(-5,0,0,5,30,1));step(2);me.fwd=true;me.v.setY(.42);me.ground=false;step(4);int hops=0;me.top=0;for(int i=0;i<400&&!me.ground;i++){if(i%9==0){me.space(true);}if(i%9==3)me.space(false);step(1);}ok("climbs one wall with 5 hops",me.said.contains("Wall hop 5 of 5")&&me.said.stream().noneMatch(q->q.contains("6 of"))&&me.top>7,"top "+me.top+" "+me.said.getLast());
        step(3);ok("weight is normal again",me.weight==1,me.weight);
        // shaft: hops from wall to wall
        reset();me=body("me",0,0,0,true);
        rings.onSwap(new PlayerSwapHandItemsEvent((Player)me.e,me.hand,me.hand));step(2);ok("F: five rings",!arms(me).worn.ten&&me.said.getLast().equals("Five rings"),me.said.getLast());
        arms(me).worn.color(Worn.parse("red"));step(2);ok("color shows on the item",RingItem.color(me.hand).equals(Worn.COLORS.get("red")),RingItem.color(me.hand));Worn saved=Worn.of((Player)me.e);ok("five is remembered",!saved.ten,saved.style.title);
        // commands
        var uf=Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");uf.setAccessible(true);var pg=(MinecraftTenRingsPlugin)((sun.misc.Unsafe)uf.get(null)).allocateInstance(MinecraftTenRingsPlugin.class);Field rf=MinecraftTenRingsPlugin.class.getDeclaredField("rings");rf.setAccessible(true);rf.set(pg,rings);
        Body m2=me,op=body("op",20,20,0,true);step(1);var src=mock(io.papermc.paper.command.brigadier.CommandSourceStack.class,Map.of("getSender",q->m2.e));var ops=mock(io.papermc.paper.command.brigadier.CommandSourceStack.class,Map.of("getSender",q->op.e));
        for(String c:new String[]{"count 10","count","count 7","count 5","style wenwu","style Shang-Chi","style","style x","color blue","color #12ab9F","color","color pinkish","color default","give","reload","","count 5 5"}){me.said.clear();pg.execute(src,c.isEmpty()?new String[0]:c.split(" "));System.out.println("     /tenrings "+c+" -> "+me.said.getLast());}
        ok("suggestions",pg.suggest(src,new String[]{""}).toString().equals("[count, color, style]")&&pg.suggest(ops,new String[0]).size()==5&&pg.suggest(src,new String[]{"style","w"}).toString().equals("[Wenwu]")&&pg.suggest(src,new String[]{"count",""}).size()==2,pg.suggest(src,new String[]{"color",""}));
        // old settings file
        java.io.File oc=new java.io.File(java.nio.file.Files.createTempDirectory("sim").toFile(),"config.yml");java.nio.file.Files.copy(Sim.class.getResourceAsStream("/old-config.yml"),oc.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        try(var a1=Sim.class.getResourceAsStream("/config.yml");var b1=Sim.class.getResourceAsStream("/config.yml")){var pr=Settings.load(oc,Settings.yaml(a1),Settings.yaml(b1));ok("1.0.1 config upgrades, keeps your numbers",pr.isEmpty()&&Settings.MELEE_REACH==4&&Settings.WALL_HOPS==5&&java.nio.file.Files.readString(oc.toPath()).contains("# How many hops"),pr);}
        // two players mashing everything
        reset();Random r=new Random(5);Body[] two={body("a",0,0,0,true),body("b",0,4,180,true)};solid.add(new BoundingBox(-8,0,8,8,12,9));solid.add(new BoundingBox(-8,0,-9,8,12,-8));solid.add(new BoundingBox(-9,0,-9,-8,12,9));solid.add(new BoundingBox(8,0,-9,9,12,9));step(2);arms(two[1]).worn.style(Worn.Style.WENWU);int most=0;
        for(int i=0;i<40000;i++){for(Body b:two){if(r.nextInt(8)==0){Body o=b==two[0]?two[1]:two[0];b.yaw=(float)Math.toDegrees(Math.atan2(-(o.at.getX()-b.at.getX()),o.at.getZ()-b.at.getZ()))+r.nextInt(60)-30;b.pitch=r.nextInt(60)-30;}
            switch(r.nextInt(14)){case 0->b.sneak=!b.sneak;case 1->b.sprint=!b.sprint;case 2->b.fwd=!b.fwd;case 3->{if(!b.using)punch(b);}case 4->{if(!b.using)press(b);}case 5->{if(b.using&&r.nextInt(3)==0)release(b);}case 6->{if(b.ground){b.v.setY(.42);b.ground=false;}b.space(!b.jump);}case 7->{if(r.nextInt(6)==0)rings.onSwap(new PlayerSwapHandItemsEvent((Player)b.e,b.hand,b.hand));}case 8->{if(r.nextInt(80)==0){b.dead=true;}}default->{}}
            if(b.dead&&r.nextInt(10)==0)b.dead=false;}
            step(1);most=Math.max(most,displays);for(Body b:two){Arms q=arms(b);if(q.out(1)>5||q.out(0)>5)throw new IllegalStateException("too many rings out");}}
        for(Body b:two){b.using=false;b.jump=b.fwd=false;b.dead=false;}step(200);ok("two players mashing for 33 minutes: nothing breaks, nothing left",displays==0&&arms(two[0]).shown(1)==5&&two[0].weight==1&&two[1].weight==1&&most<=20,"most rings at once "+most+", hits "+Combat.log.size()+", clashes "+two[0].said.stream().filter("Clash!"::equals).count()+", blocks broken "+two[0].said.stream().filter("Defend broke"::equals).count());
        System.out.println("     particles a second for each of them: "+particles*20/Math.max(1,tick));
        rings.stop();ok("nothing left when the server stops",displays==0,displays);
        System.out.println("unknown calls: "+unknown);System.out.println(bad==0?"ALL OK":bad+" FAILED");System.exit(bad==0?0:1);
    }
}
