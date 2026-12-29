package dev.edgeglass.module;

import java.net.URI;

final class Logic {
    static final int BACK=0, TABS=1, EDIT=2, SITE=3, RELOAD=4, HISTORY=5, NEW_TAB=6,
        MENU=7, NEXT=8, PREVIOUS=9, RESTORE=10, EXPAND=11, DOCK=12, NONE=-1;

    static boolean chat(String host){
        return switch(host){
            case "chat.deepseek.com","chatgpt.com","chat.openai.com","claude.ai","gemini.google.com",
                "chat.qwen.ai","chatglm.cn","www.doubao.com","doubao.com","www.kimi.com","kimi.com",
                "kimi.moonshot.cn","yuanbao.tencent.com","copilot.microsoft.com","grok.com" -> true;
            default -> false;
        };
    }

    // Only accept canonical web origins. Never show credentials, paths or a stale previous domain.
    static String origin(String url) {
        if (url == null) return null;
        int split=url.indexOf("://");
        if (split<0 || split>5) return null;
        int end=url.length();
        for (int i=split+3;i<end;i++) {
            char c=url.charAt(i);
            if(c=='/'||c=='?'||c=='#'){end=i;break;}
        }
        try {
            URI uri=URI.create(url.substring(0,end));
            String host=uri.getHost();
            boolean http="http".equalsIgnoreCase(uri.getScheme());
            if (host==null || host.isEmpty() || (!http && !"https".equalsIgnoreCase(uri.getScheme()))) return null;
            int port=uri.getPort();
            return host+(port<0 || port==(http?80:443)?"":":"+port);
        }catch (IllegalArgumentException ex) {return null;}
    }

    static int swipe(float dx,float dy) {
        if (dy < -40 && -dy > 1.15f*Math.abs(dx)) return MENU;
        if (dy > 36 && dy > 1.15f*Math.abs(dx)) return DOCK;
        if (Math.abs(dx)>50 && Math.abs(dx)>1.3f*Math.abs(dy)) return dx<0 ? NEXT : PREVIOUS;
        return NONE;
    }
    static float rubber(float offset,float max){
        return max*(float)Math.tanh(offset*.46f/max);
    }
    static float damping(boolean held,boolean position,int bounce){
        if(held) return .84f;
        return (position?.35f:.38f)+.65f*(1f-bounce/100f);
    }
    static boolean step(float[] pos,float[] goal,float[] speed,float seconds,boolean held,int bounce) {
        float dt=Math.min(.04f,Math.max(.001f,seconds));
        int n=(int)Math.ceil(dt/.004f);
        dt/=n;
        boolean active=false;
        for(int k=0;k<4;k++){
            float w=6.283185f/(held?(k<2?.15f:.13f):(k<2?.42f:.35f));
            float damping=damping(held,k<2,bounce);
            for(int j=0;j<n;j++){
                speed[k]+=(w*w*(goal[k]-pos[k])-2*damping*w*speed[k])*dt;
                pos[k]+=speed[k]*dt;
            }
            float eps=k<2?.05f:.0005f;
            if(Math.abs(pos[k]-goal[k])<eps&&Math.abs(speed[k])<eps*10){pos[k]=goal[k];speed[k]=0;}
            else active=true;
        }
        return active;
    }

    static final class Scroll {
        float startX,startY,last;
        int direction;
        boolean watch,vertical,horizontal;
        void down(float x,float y){startX=x;startY=last=y;watch=true;vertical=horizontal=false;direction=0;}
        int move(float x,float y){
            if(!watch)return 0;
            if(!vertical){
                if(Math.max(Math.abs(x-startX),Math.abs(y-startY))<7)return 0;
                if(Math.abs(x-startX)>Math.abs(y-startY)){horizontal=true;watch=false;return 0;}
                vertical=true;
            }
            // Measure a reversal from the furthest point reached in this drag.
            if(direction>0)last=Math.min(last,y);
            if(direction<0)last=Math.max(last,y);
            float delta=last-y;
            if(Math.abs(delta)<7)return 0;
            last=y;
            direction=delta>0?1:-1;
            return direction;
        }
    }
}
