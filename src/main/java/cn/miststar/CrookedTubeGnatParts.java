package cn.miststar;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Unregistered dual-pass client visual adapter. The caller controls render types and pose. */
public final class CrookedTubeGnatParts {
 private CrookedTubeGnatParts(){}
 public static LayerDefinition createLayer(boolean membranes){
  var mesh=new MeshDefinition();Map<String,PartDefinition> parts=new HashMap<>();parts.put("",mesh.getRoot());
  for(var s:CrookedTubeGnatGeometry.SECTIONS){
   var c=CubeListBuilder.create();
   if(s.membrane()==membranes)for(var b:s.boxes())
    c.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
   var p=s.neutral();
   parts.put(s.id(),parts.get(s.parent()).addOrReplaceChild(s.id(),c,PartPose.offset(p.x(),p.y(),p.z())));
  }
  return LayerDefinition.create(mesh,CrookedTubeGnatGeometry.ATLAS,CrookedTubeGnatGeometry.ATLAS);
 }
 public static ModelPart bake(boolean membranes){
  var root=createLayer(membranes).bakeRoot();animate(root,0f,0f);return root;
 }
 public static void animate(ModelPart root,float phase,float bank){
  root.xScale=root.yScale=root.zScale=CrookedTubeGnatGeometry.SCALE;
  Map<String,ModelPart> parts=new HashMap<>();parts.put("",root);
  for(var s:CrookedTubeGnatGeometry.SECTIONS){
   var model=parts.get(s.parent()).getChild(s.id());var p=CrookedTubeGnatGeometry.pose(s,phase,bank);
   model.setPos(p.x(),p.y(),p.z());model.xRot=p.pitch();model.yRot=p.yaw();model.zRot=p.roll();parts.put(s.id(),model);
  }
 }
}
