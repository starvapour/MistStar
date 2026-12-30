package cn.miststar;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.model.ExtraFaceData;
import org.apache.commons.lang3.mutable.MutableObject;
import org.joml.Vector3f;

// 直接读取本包轴对齐模型里的长元素列表，避免逐层反序列化时反复建树
public final class ModelElements {
    // 一个加载线程只在探测文件开头时用这块缓冲，解析以前就已读完。
    private static final ThreadLocal<char[]> PREFIX=ThreadLocal.withInitial(()->new char[2048]);
    private final JsonReader in;
    private final Coordinates coordinates;
    private final HashMap<String,String> textures=new HashMap<>();

    private ModelElements(Reader source) {
        coordinates=new Coordinates(source);
        in=new JsonReader(coordinates);
    }

    // 返回空值表示不适用，由调用者重新打开同一份资源，保留原加载器的诊断
    public static BlockModel read(Reader source,Function<Reader,BlockModel> original) {
        if (!source.markSupported()) return original.apply(source);
        try {
            // 跳过无元素的父模型引用和自定义加载器，短读或字段靠后的文件也可直接走原路径
            char[] prefix=PREFIX.get();
            source.mark(prefix.length);
            int length=source.read(prefix);
            source.reset();
            if (contains(prefix,length,"\"elements\"") && !contains(prefix,length,"\"loader\""))
                return new ModelElements(source).model(original);
        } catch (IOException | RuntimeException ex) {
            return null;
        }
        // 已将完整文件交给原加载器时，保留它的异常，避免再次打开并重复调用。
        return original.apply(source);
    }

    private static boolean contains(char[] text,int length,String token) {
        int n=token.length();
        outer: for (int i=0;i<=length-n;i++) {
            if (text[i]!=token.charAt(0)) continue;
            for (int j=1;j<n;j++) if (text[i+j]!=token.charAt(j)) continue outer;
            return true;
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    private BlockModel model(Function<Reader,BlockModel> original) throws IOException {
        var metadata=new JsonObject();
        var parts=new ArrayList<BlockElement>();
        in.beginObject();
        while (in.hasNext()) {
            var key=in.nextName();
            if (key.equals("loader")) return null;
            if (!key.equals("elements")) {
                metadata.add(key,JsonParser.parseReader(in));
                continue;
            }
            if (!parts.isEmpty()) return null;
            in.beginArray();
            while (in.hasNext()) {
                var part=element();
                if (part==null) return null;
                parts.add(part);
            }
            in.endArray();
        }
        in.endObject();
        if (parts.isEmpty() || in.peek()!=JsonToken.END_DOCUMENT) return null;
        // 父级、材质、手持变换、物品覆盖和渲染层仍由 NeoForge 解析
        var model=original.apply(new StringReader(metadata.toString()));
        // 若其他加载器已解析父级，空子模型的 getElements() 可能会返回共享的父级列表。
        if (model.getClass()!=BlockModel.class || model.parent!=null || model.customData.hasCustomGeometry()) return null;
        var elements=model.getElements();
        if (elements.getClass()!=ArrayList.class || !elements.isEmpty() || elements!=model.getElements()) return null;
        elements.addAll(parts);
        return model;
    }

    private BlockElement element() throws IOException {
        Vector3f from=null,to=null;
        var faces=new EnumMap<Direction,BlockElementFace>(Direction.class);
        boolean shade=true;
        in.beginObject();
        while (in.hasNext()) {
            switch (in.nextName()) {
                case "name","__comment" -> in.skipValue();
                case "from" -> from=point();
                case "to" -> to=point();
                case "shade" -> shade=in.nextBoolean();
                case "faces" -> {
                    if (!faces.isEmpty()) return null;
                    in.beginObject();
                    while (in.hasNext()) {
                        var side=Direction.byName(in.nextName());
                        var face=face();
                        if (side==null || face==null || faces.put(side,face)!=null) return null;
                    }
                    in.endObject();
                }
                default -> { return null; }
            }
        }
        in.endObject();
        if (from==null || to==null || faces.isEmpty()) return null;
        return new BlockElement(from,to,faces,null,shade);
    }

    private BlockElementFace face() throws IOException {
        Direction cull=null;
        int tint=-1,rotation=0;
        String texture=null;
        float[] uv=null;
        ExtraFaceData extra=null;
        in.beginObject();
        while (in.hasNext()) {
            switch (in.nextName()) {
                case "texture" -> texture=textures.computeIfAbsent(in.nextString(),s->s);
                case "uv" -> {
                    in.beginArray();
                    uv=new float[]{coordinates.first(),coordinates.next(),coordinates.next(),coordinates.next()};
                    in.endArray();
                }
                case "tintindex" -> {
                    if (in.peek()!=JsonToken.NUMBER) return null;
                    tint=in.nextInt();
                }
                case "rotation" -> {
                    if (in.peek()!=JsonToken.NUMBER) return null;
                    rotation=in.nextInt();
                }
                case "cullface" -> cull=Direction.byName(in.nextString());
                case "neoforge_data" -> extra=ExtraFaceData.read(JsonParser.parseReader(in),null);
                default -> { return null; }
            }
        }
        in.endObject();
        if (texture==null || rotation<0 || rotation>270 || rotation%90!=0) return null;
        return new BlockElementFace(cull,tint,texture,new BlockFaceUV(uv,rotation),extra,new MutableObject<>());
    }

    private Vector3f point() throws IOException {
        in.beginArray();
        float x=coordinates.first(),y=coordinates.next(),z=coordinates.next();
        in.endArray();
        if (x<-16 || x>32 || y<-16 || y>32 || z<-16 || z>32) return null;
        return new Vector3f(x,y,z);
    }

    // 每次交给 Gson 的内容最多读到下一个左方括号。仅已识别的坐标数组直接读数，
    // 两端括号和其余 JSON 仍由 Gson 读取。非标准数字和扩展语法回到原加载器
    private static final class Coordinates extends Reader {
        private final Reader source;
        private final char[] buffer=new char[1024],token=new char[24];
        private final String[] keys=new String[512];
        private final float[] values=new float[512];
        private int at,end;

        Coordinates(Reader source) { this.source=source; }

        private int peek() throws IOException {
            if (at==end) {
                int n=source.read(buffer);
                if (n<=0) return -1;
                at=0;
                end=n;
            }
            return buffer[at];
        }

        @Override public int read(char[] dst,int offset,int length) throws IOException {
            if (length==0) return 0;
            if (peek()<0) return -1;
            int start=at,limit=Math.min(end,at+length);
            while (at<limit && buffer[at++]!='[') {}
            System.arraycopy(buffer,start,dst,offset,at-start);
            return at-start;
        }

        @Override public void close() throws IOException { source.close(); }

        private int space() throws IOException {
            int c;
            while ((c=peek())==' ' || c=='\n' || c=='\r' || c=='\t') at++;
            return c;
        }

        float first() throws IOException {
            if (at==0 || buffer[at-1]!='[') throw new NumberFormatException();
            return number();
        }

        float next() throws IOException {
            if (space()!=',') throw new NumberFormatException();
            at++;
            return number();
        }

        private float number() throws IOException {
            int n=0,hash=0;
            for (int c=space();c>='0' && c<='9' || c=='-' || c=='.';c=peek()) {
                if (n==token.length) throw new NumberFormatException();
                token[n++]=(char)c;
                hash=31*hash+c;
                at++;
            }
            // 取乘法散列的高 9 位。槽位冲突只会替换已有词元，命中须逐字符相等。
            int slot=(hash*0x9e3779b9)>>>23;
            String key=keys[slot];
            if (key!=null && key.length()==n) {
                int i=0;
                while (i<n && key.charAt(i)==token[i]) i++;
                if (i==n) return values[slot];
            }
            // Float.parseFloat 也接受 JSON 以外的拼法，先排除缺整部、尾点和前导零
            int first=token[0]=='-'?1:0;
            if (first>=n || token[first]=='.' || token[n-1]=='.'
                    || token[first]=='0' && first+1<n && token[first+1]!='.') throw new NumberFormatException();
            key=new String(token,0,n);
            float value=Float.parseFloat(key);
            keys[slot]=key;
            return values[slot]=value;
        }
    }
}
