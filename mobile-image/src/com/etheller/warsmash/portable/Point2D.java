package com.etheller.warsmash.portable;
public abstract class Point2D {
 public abstract double getX(); public abstract double getY();
 public double distance(double x,double y){return Math.hypot(getX()-x,getY()-y);}
 public double distance(Point2D p){return distance(p.getX(),p.getY());}
 public static class Float extends Point2D { public float x,y;public Float(){} public Float(float x,float y){this.x=x;this.y=y;}public double getX(){return x;}public double getY(){return y;}public void setLocation(double x,double y){this.x=(float)x;this.y=(float)y;} }
}
