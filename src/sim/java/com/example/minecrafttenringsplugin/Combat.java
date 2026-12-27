package com.example.minecrafttenringsplugin;
import org.bukkit.Location;import org.bukkit.entity.*;import org.bukkit.util.*;
/** Stand-in: only writes down who is hit. */
final class Combat {
    static java.util.List<String> log=new java.util.ArrayList<>();static java.util.Map<Object,Double> dealt=new java.util.HashMap<>();static boolean dealing;
    static boolean hurt(LivingEntity v,double a,Player by,Vector way,double s){
        dealing=true;try{if(!Sim.damage(v,by,a))return false;}finally{dealing=false;}
        dealt.merge(v,a/2,Double::sum);log.add(v.getName()+" "+a/2);return true;}
    static void shove(LivingEntity v,Player by,Vector way,double s){log.add(v.getName()+" shoved");}
    static boolean isRingHit(){return dealing;}static boolean isAsking(){return false;}
    static boolean isTarget(Entity e,Player by){return e!=by;}
    static boolean isAimable(Entity e,Player by){return e!=by;}
    static double away(Entity e,Location w){BoundingBox b=e.getBoundingBox();return w.toVector().distance(new Vector(Math.clamp(w.getX(),b.getMinX(),b.getMaxX()),Math.clamp(w.getY(),b.getMinY(),b.getMaxY()),Math.clamp(w.getZ(),b.getMinZ(),b.getMaxZ())));}
}
