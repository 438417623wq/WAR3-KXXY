package com.etheller.warsmash.desktop;
import java.lang.reflect.*;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;

/** Independent structural checks: no GL context/simulation needed for sparse node allocation. */
public final class PathGridAllocationTest {
 public static void main(String[] args)throws Exception {
  War3MapWpm data=new War3MapWpm(null);data.getSize()[0]=64;data.getSize()[1]=48;data.setPathing(new short[64*48]);
  PathingGrid grid=new PathingGrid(data,new float[]{-1024,-768});CPathfindingProcessor processor=new CPathfindingProcessor(grid,null);
  Field cellsField=CPathfindingProcessor.class.getDeclaredField("nodes"),cornersField=CPathfindingProcessor.class.getDeclaredField("cornerNodes");cellsField.setAccessible(true);cornersField.setAccessible(true);
  Object[][] cells=(Object[][])cellsField.get(processor),corners=(Object[][])cornersField.get(processor);
  for(Object[] row:cells)for(Object n:row)check(n==null,"eager cell allocation");for(Object[] row:corners)for(Object n:row)check(n==null,"eager corner allocation");
  Method node=CPathfindingProcessor.class.getDeclaredMethod("node",cellsField.getType(),int.class,int.class);node.setAccessible(true);
  Object first=node.invoke(processor,cells,3,7),again=node.invoke(processor,cells,3,7),corner=node.invoke(processor,corners,3,7);
  check(first==again&&first!=corner,"node caching / grid independence");
  Field point=first.getClass().getDeclaredField("point");point.setAccessible(true);
  java.awt.geom.Point2D p=(java.awt.geom.Point2D)point.get(first),c=(java.awt.geom.Point2D)point.get(corner);
  check(p.getX()==grid.getWorldX(7)&&p.getY()==grid.getWorldY(3),"cell world mapping");
  check(c.getX()==grid.getWorldXFromCorner(7)&&c.getY()==grid.getWorldYFromCorner(3),"corner world mapping");
  int count=0;for(Object[] row:cells)for(Object n:row)if(n!=null)count++;for(Object[] row:corners)for(Object n:row)if(n!=null)count++;
  check(count==2,"only visited nodes allocated");System.out.println("PASS: sparse node allocation, stable identity, distinct grids and exact cell/corner coordinates");
 }
 static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
