package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import static cn.miststar.GreenVineSnakeGeometry.*;

final class GreenVineSnakeRenderer extends EntityRenderer<GreenVineSnake> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/green_vine_snake.png");
    private static final float UNIT=SCALE/16;
    private final ModelPart model=GreenVineSnakeParts.bake();
    private final ModelPart[] spine=new ModelPart[LINKS+1];
    private final ModelPart tongue;

    GreenVineSnakeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.18f;
        for (var s:SECTIONS) spine[s.index()]=model.getChild(s.id());
        var uv=SECTIONS.getLast().boxes().stream().filter(b->b.material().equals("tip")).findFirst().orElseThrow();
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("filament",CubeListBuilder.create().texOffs(uv.u(),uv.v())
                .addBox(-.5f,0,-.5f,1,1,1),PartPose.ZERO);
        tongue=LayerDefinition.create(mesh,ATLAS,ATLAS).bakeRoot().getChild("filament");
    }
    @Override public ResourceLocation getTextureLocation(GreenVineSnake mob) { return SKIN; }

    @Override public void render(GreenVineSnake mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        boolean hanging=mob.hanging();
        if (hanging) yaw=mob.wall().getOpposite().toYRot();
        shadowRadius=hanging?0:.18f;
        float age=mob.tickCount+partial;
        var victim=mob.grip()<0?null:mob.level().getEntity(mob.grip());
        float pulse=victim==null?0:Mth.clamp((age-mob.actionStart)/5,0,1);
        GreenVineSnakeParts.animate(model,age,hanging?.06f+pulse*.65f:0);
        for (int i=0;i<=LINKS;i++) {
            var link=spine[i];
            link.yScale=1;
            if (hanging) {
                // 头探出上方岩缝，细尾自然下垂
                link.setPos(-link.x,-link.y-.042f/UNIT,link.z+.36f/UNIT);
                link.zRot+=Mth.PI;
            } else {
                float bend=mob.walkAnimation.speed(partial)*Mth.sin(age*.25f-i*.41f);
                float a=Mth.HALF_PI+(i-LINKS)*.306f+.065f*bend;
                link.setPos(10.4f*Mth.sin(a),-2.6f-.38f*bend,10.4f*Mth.cos(a));
                link.xRot=-Mth.HALF_PI;
                link.yRot=a-Mth.HALF_PI+.153f;
                link.zRot=0;
            }
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        var into=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        if (victim!=null && pulse>.01f) {
            var d=victim.getPosition(partial).subtract(mob.getPosition(partial));
            double r=Math.toRadians(yaw),c=Math.cos(r),s=Math.sin(r);
            var wrist=new Vec3(c*d.x+s*d.z,-d.y-victim.getBbHeight()*.55,s*d.x-c*d.z);
            if (wrist.lengthSqr()<6) wrap(wrist,pulse,pose,into,light,overlay);
        }
        model.render(pose,into,light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
    private static Vec3 point(ModelPart p) {
        return new Vec3(p.x*UNIT,p.y*UNIT,p.z*UNIT);
    }
    private static void aim(ModelPart part,Vec3 start,Vec3 end) {
        var d=end.subtract(start);
        part.setPos((float)start.x/UNIT,(float)start.y/UNIT,(float)start.z/UNIT);
        part.xRot=(float)Math.atan2(d.z,Math.hypot(d.x,d.y));
        part.yRot=0;
        part.zRot=(float)Math.atan2(-d.x,d.y);
    }
    private void wrap(Vec3 wrist,float pulse,PoseStack pose,VertexConsumer into,int light,int overlay) {
        // 尾端先绕手，背部沿原有各节收向攻击目标
        Vec3 base=point(spine[LINKS]);
        Vec3 reach=wrist.subtract(base);
        Vec3 head=base.add(reach.normalize().scale(Math.min(.50,reach.length()*.5)*pulse));
        Vec3 arm=wrist.add(-.13,0,0);
        Vec3 next=head;
        for (int i=LINKS-1;i>=0;i--) {
            double a=i*1.25;
            Vec3 goal=i<=5?arm.add(.07*Math.cos(a),.025*(i-2),.07*Math.sin(a))
                    :arm.lerp(head,(i-5)/12.0).add(.09*Math.sin((i-5)*Math.PI/12),0,0);
            Vec3 pos=point(spine[i]).lerp(goal,pulse);
            aim(spine[i],pos,next);
            spine[i].yScale=Math.max(.14f,(float)pos.distanceTo(next)/(3.18f*UNIT));
            next=pos;
        }
        var axis=wrist.subtract(head).normalize();
        aim(spine[LINKS],head,wrist);
        Vec3 snout=head.add(axis.scale(6.5*UNIT));
        double length=Math.min(.76,Math.max(0,head.distanceTo(wrist)-6.5*UNIT))*pulse;
        if (length<.03) return;
        Vec3 prev=snout;
        var tangent=axis.cross(Math.abs(axis.y)>.9?new Vec3(1,0,0):new Vec3(0,1,0)).normalize();
        var bitangent=axis.cross(tangent);
        for (int i=1;i<=12;i++) {
            double t=i/12., angle=4*Math.PI*t, radius=.02*Math.sin(Math.PI*t);
            Vec3 end=snout.add(axis.scale(t*length)).add(tangent.scale(radius*Math.sin(angle))).add(bitangent.scale(radius*Math.cos(angle)));
            aim(tongue,prev,end);
            tongue.setPos((float)prev.x*16,(float)prev.y*16,(float)prev.z*16);
            tongue.xScale=tongue.zScale=.145f;
            tongue.yScale=(float)prev.distanceTo(end)*16.2f;
            tongue.render(pose,into,light,overlay);
            prev=end;
        }
    }
}
