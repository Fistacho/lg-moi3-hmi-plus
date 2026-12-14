package moi3.performance;

import java.io.*;
import java.util.zip.InflaterInputStream;

/** Small non-interlaced PNG decoder for editable module artwork. */
final class PngRgba {
    final int width,height;final byte[] pixels;
    private PngRgba(int width,int height,byte[] pixels){this.width=width;this.height=height;this.pixels=pixels;}
    static PngRgba read(InputStream source)throws IOException{
        DataInputStream in=new DataInputStream(source);if(in.readLong()!=0x89504e470d0a1a0aL)throw new IOException("PNG signature");
        int width=0,height=0,type=-1;ByteArrayOutputStream packed=new ByteArrayOutputStream();
        while(true){int length=in.readInt();if(length<0||length>64*1024*1024)throw new IOException("PNG chunk length");byte[] name=new byte[4];in.readFully(name);String chunk=new String(name,"US-ASCII");byte[] data=new byte[length];in.readFully(data);in.readInt();
            if("IHDR".equals(chunk)){DataInputStream h=new DataInputStream(new ByteArrayInputStream(data));width=h.readInt();height=h.readInt();int depth=h.readUnsignedByte();type=h.readUnsignedByte();if(depth!=8||h.readUnsignedByte()!=0||h.readUnsignedByte()!=0||h.readUnsignedByte()!=0)throw new IOException("Only 8-bit non-interlaced PNG is supported");}
            else if("IDAT".equals(chunk))packed.write(data);else if("IEND".equals(chunk))break;
        }
        if(width<1||height<1||width>2048||height>2048)throw new IOException("PNG dimensions");int channels=type==6?4:type==2?3:type==4?2:type==0?1:0;if(channels==0)throw new IOException("PNG color type "+type);
        int stride=width*channels;byte[] filtered=new byte[(stride+1)*height];try(InflaterInputStream z=new InflaterInputStream(new ByteArrayInputStream(packed.toByteArray()))){int offset=0,count;while(offset<filtered.length&&(count=z.read(filtered,offset,filtered.length-offset))>0)offset+=count;if(offset!=filtered.length)throw new IOException("Truncated PNG pixels");}
        byte[] raw=new byte[stride*height],rgba=new byte[width*height*4];int input=0;
        for(int y=0;y<height;y++){int filter=filtered[input++]&255,row=y*stride,prior=row-stride;for(int x=0;x<stride;x++){int value=filtered[input++]&255,left=x>=channels?raw[row+x-channels]&255:0,up=y>0?raw[prior+x]&255:0,upperLeft=y>0&&x>=channels?raw[prior+x-channels]&255:0;
                if(filter==1)value=(value+left)&255;else if(filter==2)value=(value+up)&255;else if(filter==3)value=(value+((left+up)>>>1))&255;else if(filter==4)value=(value+paeth(left,up,upperLeft))&255;else if(filter!=0)throw new IOException("PNG filter "+filter);raw[row+x]=(byte)value;}
            for(int x=0;x<width;x++){int s=row+x*channels,d=(y*width+x)*4;if(type==6){rgba[d]=raw[s];rgba[d+1]=raw[s+1];rgba[d+2]=raw[s+2];rgba[d+3]=raw[s+3];}else if(type==2){rgba[d]=raw[s];rgba[d+1]=raw[s+1];rgba[d+2]=raw[s+2];rgba[d+3]=(byte)255;}else {byte gray=raw[s];rgba[d]=gray;rgba[d+1]=gray;rgba[d+2]=gray;rgba[d+3]=type==4?raw[s+1]:(byte)255;}}
        }
        return new PngRgba(width,height,rgba);
    }
    private static int paeth(int a,int b,int c){int p=a+b-c,pa=Math.abs(p-a),pb=Math.abs(p-b),pc=Math.abs(p-c);return pa<=pb&&pa<=pc?a:pb<=pc?b:c;}
}
