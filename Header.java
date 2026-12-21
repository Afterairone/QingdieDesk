package cn.afterair.desk;

// Match a centered title and both trailing controls on a plain toolbar.
// All three regions must repeat at the same vertical offset.
final class Header {
 static final int WIDTH=360, HEIGHT=108;
 static int duplicate(int[] pixels){
   int best=0;
   double strongest=.72;
   for(int gap=32;gap<=56;gap++){
     double score=1;
     for(int group=0;group<3;group++){
       int left=group==0?145:group==1?286:321;
       int right=group==0?215:group==1?320:354;
       long aa=0,bb=0,ab=0;
       int count=0;
       for(int y=5;y<Math.min(37,gap-2);y++){
         int i=y*WIDTH,j=i+gap*WIDTH;
         int bg=pixels[i+90]&255;
         if(Math.abs(bg-(pixels[j+90]&255))>18){score=0;break;}
         for(int x=left;x<right;x++){
           int a=Math.max(0,Math.abs((pixels[i+x]&255)-bg)-20);
           int b=Math.max(0,Math.abs((pixels[j+x]&255)-bg)-20);
           aa+=a*a;bb+=b*b;ab+=a*b;
           if(a>40)count++;
         }
       }
       if(count<18||count>500||aa<90000||bb<90000){score=0;break;}
       score=Math.min(score,ab/Math.sqrt((double)aa*bb));
       if(score<=strongest)break;
     }
     if(score>strongest){strongest=score;best=gap;}
   }
   if(best==0)return 0;
   int bg=pixels[90+WIDTH*10]&255;
   for(int y=0;y<best;y+=2)for(int x=40;x<284;x+=2){
     if(x>=140&&x<=220)continue;
     if(Math.abs((pixels[y*WIDTH+x]&255)-bg)>24)return 0;
   }
   return best;
 }
}


