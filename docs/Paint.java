import java.awt.*;import java.awt.geom.*;import java.awt.image.*;import java.io.*;import java.util.*;import javax.imageio.ImageIO;
public class Paint{
 static final int W=1080,H=810; static float[] out=new float[W*H*3];
 static float hash(int x,int y,int s){int h=x*374761393+y*668265263+s*1274126177;h=(h^(h>>>13))*1274126177;h^=h>>>16;return (h&0xffffff)/(float)0xffffff;}
 static float vn(float x,float y,int s){int i=(int)Math.floor(x),j=(int)Math.floor(y);float a=x-i,b=y-j;a=a*a*(3-2*a);b=b*b*(3-2*b);
  return (hash(i,j,s)*(1-a)+hash(i+1,j,s)*a)*(1-b)+(hash(i,j+1,s)*(1-a)+hash(i+1,j+1,s)*a)*b;}
 static float fbm(float x,float y,int s,int o){float v=0,a=.5f,n=0;for(int k=0;k<o;k++){v+=a*vn(x,y,s+k*17);n+=a;x*=2.03f;y*=2.03f;a*=.5f;}return v/n;}
 static float[] blur(float[] m,int r){float[] a=m.clone(),b=new float[m.length];for(int p=0;p<2;p++){
  for(int y=0;y<H;y++){float s=0;for(int x=-r;x<=r;x++)s+=a[y*W+Math.max(0,Math.min(W-1,x))];for(int x=0;x<W;x++){b[y*W+x]=s/(2*r+1);s+=a[y*W+Math.min(W-1,x+r+1)]-a[y*W+Math.max(0,x-r)];}}
  for(int x=0;x<W;x++){float s=0;for(int y=-r;y<=r;y++)s+=b[Math.max(0,Math.min(H-1,y))*W+x];for(int y=0;y<H;y++){a[y*W+x]=s/(2*r+1);s+=b[Math.min(H-1,y+r+1)*W+x]-b[Math.max(0,y-r)*W+x];}}}return a;}
 interface D{float f(float x,float y);}
 static void wash(Shape sh,int rgb,float str,int seed,float wob,int soft,float edge,D den){
  BufferedImage im=new BufferedImage(W,H,BufferedImage.TYPE_BYTE_GRAY);Graphics2D g=im.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.setColor(Color.WHITE);g.fill(sh);
  byte[] d=((DataBufferByte)im.getRaster().getDataBuffer()).getData();float[] m=new float[W*H];
  for(int y=0;y<H;y++)for(int x=0;x<W;x++){float dx=(fbm(x/45f,y/45f,seed,4)-.5f)*wob*2,dy=(fbm(x/45f,y/45f,seed+99,4)-.5f)*wob*2;
   int u=Math.max(0,Math.min(W-1,Math.round(x+dx))),v=Math.max(0,Math.min(H-1,Math.round(y+dy)));m[y*W+x]=(d[v*W+u]&255)/255f;}
  float[] b=blur(m,7);if(soft>0)m=blur(m,soft);else m=blur(m,1);
  float[] ab={-(float)Math.log(((rgb>>16&255)+1)/256.),-(float)Math.log(((rgb>>8&255)+1)/256.),-(float)Math.log(((rgb&255)+1)/256.)};
  for(int y=0;y<H;y++)for(int x=0;x<W;x++){int i=y*W+x;if(m[i]<.004)continue;
   float bloom=fbm(x/150f,y/150f,seed+7,5),gran=fbm(x/3f,y/3f,5,2);
   float k=.35f+1.3f*bloom+.55f*(gran-.5f);k+=edge*Math.max(0,1-b[i])*1.5f;
   k*=m[i]*str*den.f(x,y);if(k<0)k=0;for(int c=0;c<3;c++)out[i*3+c]*=(float)Math.exp(-ab[c]*k);}}
 static float nx(int x){return x/(float)W;}
 static double far(double x){return 400-70*Math.sin(x/170.+.6)-38*Math.sin(x/71.+2)-10*Math.sin(x/23.);}
 static double mid(double x){return 490-48*Math.sin(x/210.+2.6)-16*Math.sin(x/63.);}
 static double near(double x){return 610-62*Math.sin(x/300.+.3)-9*Math.sin(x/80.);}
 interface F{double f(double x);}
 static Path2D band(F t,F b){Path2D p=new Path2D.Double();p.moveTo(45,t.f(45));for(int x=45;x<=W-45;x+=5)p.lineTo(x,t.f(x));for(int x=W-45;x>=45;x-=5)p.lineTo(x,b.f(x));p.closePath();return p;}
 static Path2D line(F t){Path2D p=new Path2D.Double();p.moveTo(45,t.f(45));for(int x=45;x<=W-45;x+=5)p.lineTo(x,t.f(x));return p;}
 static Path2D fir(double x,double y,double h,int s){Path2D p=new Path2D.Double();int n=9;p.moveTo(x,y-h);for(int i=1;i<=n;i++){double w=h*.25*i/n*(.75+.5*hash(i,s,3)),yy=y-h+h*.93*i/n;p.lineTo(x+w,yy);p.lineTo(x+w*.45,yy-h*.02);}
  p.lineTo(x+h*.02,y);p.lineTo(x-h*.02,y);for(int i=n;i>=1;i--){double w=h*.25*i/n*(.75+.5*hash(i,s,4)),yy=y-h+h*.93*i/n;p.lineTo(x-w*.45,yy-h*.02);p.lineTo(x-w,yy);}p.closePath();return p;}
 static double[][] T={{130,655,250},{212,668,180},{62+20,690,150},{880,650,215},{955,668,290},{815,640,130}};
 static Path2D path(){Path2D p=new Path2D.Double();p.moveTo(470,765);p.curveTo(500,700,680,690,610,640);p.curveTo(570,612,560,600,600,578);p.lineTo(612,578);p.curveTo(590,602,610,612,660,636);p.curveTo(760,690,640,710,655,765);p.closePath();return p;}
 static Path2D birds(){Path2D p=new Path2D.Double();double[][] b={{420,205,15},{462,182,11},{498,212,9}};for(double[] q:b){p.moveTo(q[0]-q[2],q[1]-q[2]*.4);p.quadTo(q[0]-q[2]*.4,q[1]-q[2]*.7,q[0],q[1]);p.quadTo(q[0]+q[2]*.4,q[1]-q[2]*.7,q[0]+q[2],q[1]-q[2]*.4);}return p;}
 public static void main(String[] a)throws Exception{for(int st=0;st<8;st+=1)render(st);}
 static void render(int st)throws Exception{
  for(int y=0;y<H;y++)for(int x=0;x<W;x++){float n=(fbm(x/4f,y/4f,1,3)-.5f)*.05f+(fbm(x/300f,y/300f,2,2)-.5f)*.03f;int i=(y*W+x)*3;out[i]=.978f+n;out[i+1]=.955f+n;out[i+2]=.905f+n;}
  // pencil
  BufferedImage pi=new BufferedImage(W,H,BufferedImage.TYPE_BYTE_GRAY);Graphics2D g=pi.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);g.setColor(Color.WHITE);g.setStroke(new BasicStroke(2.1f));
  Ellipse2D sun=new Ellipse2D.Double(655,150,130,130);
  Area sk=new Area(band(x->0,x->far(x)));Area fa=new Area(band(x->far(x),x->mid(x)));Area mi=new Area(band(x->mid(x),x->near(x)));
  Area trees=new Area();for(int i=0;i<T.length;i++)trees.add(new Area(fir(T[i][0],T[i][1],T[i][2],i)));
  Shape[] ls={line(x->far(x)),line(x->mid(x)),line(x->near(x))};
  Area notTree=new Area(new Rectangle(0,0,W,H));notTree.subtract(trees);g.setClip(notTree);for(Shape s:ls)g.draw(s);g.setClip(null);g.draw(sun);g.draw(path());for(int i=0;i<T.length;i++)g.draw(fir(T[i][0],T[i][1],T[i][2],i));g.draw(birds());
  byte[] d=((DataBufferByte)pi.getRaster().getDataBuffer()).getData();
  for(int y=0;y<H;y++)for(int x=0;x<W;x++){int u=Math.min(W-1,Math.max(0,Math.round(x+(fbm(x/30f,y/30f,50,2)-.5f)*7))),v=Math.min(H-1,Math.max(0,Math.round(y+(fbm(x/30f,y/30f,51,2)-.5f)*7)));
   float k=(d[v*W+u]&255)/255f*(.15f+.75f*fbm(x/2.5f,y/2.5f,52,2))*.85f;for(int c=0;c<3;c++)out[(y*W+x)*3+c]*=1-k;}
  if((st&1)!=0){ // sky
   Area s=new Area(band(x->50+8*Math.sin(x/60.),x->far(x)));s.subtract(new Area(new Ellipse2D.Double(648,143,144,144)));
   wash(s,0x7FA6C4,.95f,11,16,2,.5f,(x,y)->Math.max(.08f,1.15f-y/330f));
   wash(s,0xF0BBA0,.85f,12,18,3,.3f,(x,y)->Math.max(0,Math.min(1.1f,(y-130)/210f)));
   wash(sun,0xE8AE3C,1.15f,13,4,1,.7f,(x,y)->1);
   wash(birds().createTransformedShape(null) instanceof Path2D?new BasicStroke(3.4f,1,1).createStrokedShape(birds()):null,0x4A4650,1.3f,14,2,0,0,(x,y)->1);}
  if((st&2)!=0){
   wash(fa,0x8E8DB5,1.05f,21,5,1,.8f,(x,y)->Math.max(.3f,1.2f-(float)(y-far(x))/150f));
   wash(mi,0x5F86A0,1.1f,22,5,1,.8f,(x,y)->Math.max(.3f,1.25f-(float)(y-mid(x))/150f));}
  if((st&4)!=0){
   Area n=new Area(band(x->near(x),x->755+7*Math.sin(x/50.)));n.subtract(new Area(path()));
   wash(n,0xB9A24F,.95f,31,7,1,.8f,(x,y)->1);wash(n,0x7E8F4E,.8f,32,9,4,.2f,(x,y)->Math.max(0,(y-600)/140f));
   wash(path(),0xE3C08A,.6f,33,4,1,.6f,(x,y)->1);
   for(int i=0;i<T.length;i++){Shape t=fir(T[i][0],T[i][1],T[i][2],i);wash(t,i%2==0?0x3F6B5C:0x4F7A5A,1.35f,40+i,4,0,.5f,(x,y)->1);}}
  BufferedImage im=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);for(int i=0;i<W*H;i++){int p=0;for(int c=0;c<3;c++)p=p<<8|Math.max(0,Math.min(255,Math.round(out[i*3+c]*255)));im.setRGB(i%W,i/W,p);}
  ImageIO.write(im,"png",new File("p"+st+".png"));}
}
