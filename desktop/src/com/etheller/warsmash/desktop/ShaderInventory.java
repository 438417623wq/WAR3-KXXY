package com.etheller.warsmash.desktop;

import java.nio.file.*;
import java.util.*;
import com.etheller.warsmash.viewer5.gl.ShaderDialect;
import com.etheller.warsmash.viewer5.handlers.mdx.*;
import com.etheller.warsmash.viewer5.handlers.w3x.*;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.TerrainShaders;

/** The runtime factory families, enumerated without creating an OpenGL context. */
public final class ShaderInventory {
 private static final Map<String,String[]> programs=new LinkedHashMap<>();
 private static void pair(String name,String vertex,String fragment){programs.put(name,new String[]{vertex,fragment});}
 public static void main(String[] args)throws Exception {
  Path out=Paths.get(args[0]);Files.createDirectories(out);
  for(MdxHandler.ShaderEnvironmentType env:MdxHandler.ShaderEnvironmentType.values()){
   MdxHandler.CURRENT_SHADER_TYPE=env;String prefix=env.name().toLowerCase(Locale.ROOT)+"-";
   pair(prefix+"mdx",MdxShaders.vsComplex(),MdxShaders.fsComplex);
   pair(prefix+"mdx-extended","#define EXTENDED_BONES\n"+MdxShaders.vsComplex(),MdxShaders.fsComplex);
   pair(prefix+"mdx-shadow",MdxShaders.vsComplex(),MdxShaders.fsComplexShadowMap);
   pair(prefix+"mdx-extended-shadow","#define EXTENDED_BONES\n"+MdxShaders.vsComplex(),MdxShaders.fsComplexShadowMap);
   pair(prefix+"particles-ribbon-splats",MdxShaders.vsParticles(),MdxShaders.fsParticles);
   pair(prefix+"mdx-hd",MdxShaders.vsHd,MdxShaders.fsHd());
  }
  pair("simple-instanced",MdxShaders.vsSimple,MdxShaders.fsSimple);
  pair("lightning",MdxShaders.vsLightning,MdxShaders.fsLightning);
  pair("terrain",TerrainShaders.Terrain.vert(),TerrainShaders.Terrain.frag);
  pair("cliffs",TerrainShaders.Cliffs.vert(),TerrainShaders.Cliffs.frag);
  pair("water",TerrainShaders.Water.vert(),TerrainShaders.Water.frag);
  pair("ubersplat",W3xShaders.UberSplat.vert(),W3xShaders.UberSplat.frag);
  pair("dynamic-shadow",DynamicShadowManager.vertexShader,DynamicShadowManager.fragmentShader);
  String[] modes={"ONLY_DIFFUSE","ONLY_NORMAL_MAP","ONLY_OCCLUSION","ONLY_ROUGHNESS","ONLY_METALLIC","ONLY_TC_FACTOR","ONLY_EMISSIVE","ONLY_TEXCOORDS","ONLY_NORMALS","ONLY_TANGENTS"};
  for(String mode:modes)pair("hd-debug-"+mode.toLowerCase(Locale.ROOT),"#define "+mode+"\n"+MdxShaders.vsHd,"#define "+mode+"\n"+MdxShaders.fsHd());
  List<String> manifest=new ArrayList<>();manifest.add("target\tprogram\tvertex\tfragment");
  for(boolean es:new boolean[]{true,false})for(Map.Entry<String,String[]> e:programs.entrySet()){
   String target=es?"gles300":"gl330",name=target+"-"+e.getKey();
   Files.writeString(out.resolve(name+".vert"),ShaderDialect.source(e.getValue()[0],es));
   Files.writeString(out.resolve(name+".frag"),ShaderDialect.source(e.getValue()[1],es));
   manifest.add(target+"\t"+e.getKey()+"\t"+name+".vert\t"+name+".frag");
  }
  Files.write(out.resolve("manifest.tsv"),manifest);System.out.println("Shader pairs exported: "+programs.size()+" x2 targets");
 }
}
