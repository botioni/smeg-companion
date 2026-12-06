"""lat/lon <-> coordonate harta 020 (metri) <-> pid parcela."""
import math
from map020_roads import utm_inv
def utm_fwd(lat,lon,cm=10.2,k0=0.9996,a=6378137.0,f=1/298.257223563):
    n=f/(2-f);A=a/(1+n)*(1+n*n/4+n**4/64)
    al=(n/2-2*n*n/3+5*n**3/16, 13*n*n/48-3*n**3/5, 61*n**3/240)
    e=math.sqrt(f*(2-f))
    phi=math.radians(lat);lam=math.radians(lon-cm)
    t=math.sinh(math.atanh(math.sin(phi))-e*math.atanh(e*math.sin(phi)))
    xi=math.atan2(t,math.cos(lam));eta=math.atanh(math.sin(lam)/math.sqrt(1+t*t))
    xi2=xi+sum(c*math.sin(2*j*xi)*math.cosh(2*j*eta) for j,c in enumerate(al,1))
    eta2=eta+sum(c*math.cos(2*j*xi)*math.sinh(2*j*eta) for j,c in enumerate(al,1))
    return k0*A*eta2, k0*A*xi2
# Deplasare masurata (potrivire DRS<->OSM in Bucuresti/Cluj/Constanta: (+90..104, +170..196) m): harta PSA = OSM(UTM CM 10.2) + (98,186)
DX,DY=98.0,186.0
def ll_to_xy(lat,lon):
    E,N=utm_fwd(lat,lon);return E+3350000+DX,N-3100000+DY
def xy_to_ll(x,y): return utm_inv(x-3350000-DX,y+3100000-DY,10.2)
def parcel_of(x,y):
    col=int(x//1000);row=int(y//1000)
    u=(col//256)+(row//256)*28
    b1=(((row>>4)&15)<<4)|((col>>4)&15);b0=((row&15)<<4)|(col&15)
    return (b0,b1,u),col,row
def pid_bytes(pid): return bytes([pid[0],pid[1],pid[2]>>8,pid[2]&255])
def pid_to_colrow(pid):
    b0,b1,u=pid
    return (u%28)*256+(b1&15)*16+(b0&15),(u//28)*256+(b1>>4)*16+(b0>>4)
def super_index(pid): return pid[2]*256+pid[1]
