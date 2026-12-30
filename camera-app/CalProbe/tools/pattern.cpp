// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Writes the blue noise the search used, ready for the camera code: steps/blue.h
#include "jpeg.h"
int main(){auto d=dither("blue");FILE*f=fopen("steps/blue.h","w");fprintf(f,"// Blue noise by void and cluster, made by pattern.cpp. 64 rows of 64 pixel pairs, 0 to 15 for U, Y0, V, Y1 from the low byte up.\nstatic const uint32_t BLUE16[64][64]={\n");for(int y=0;y<64;y++){fprintf(f,"{");for(int x=0;x<64;x++){auto&t=d[y*64+x];fprintf(f,"%s0x%08xu",x?",":"",t[0]|t[1]<<8|t[2]<<16|(uint32_t)t[3]<<24);}fprintf(f,"}%s\n",y<63?",":"};");}fclose(f);}
