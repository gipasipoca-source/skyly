# Luci notturne vere: NASA Earth Observatory, Black Marble 2016 (immagine libera). Uso: python3 nightmap.py BlackMarble_2016_3km.jpg res/drawable-nodpi
import sys,numpy as np
from PIL import Image
Image.MAX_IMAGE_PIXELS=None
a=np.asarray(Image.open(sys.argv[1]).convert('RGB')).astype('float32'); r,b=a[...,0],a[...,2]
L=np.clip((r-46-np.clip(b-r,0,40)*.8)/200,0,1)          # toglie il blu del suolo, resta la luce
im=np.asarray(Image.fromarray((L*255).astype('uint8')).resize((8192,4096),Image.BOX)).astype('float32')/255
im=(np.clip((im-.012)*1.15,0,1)**.62*255).astype('uint8')  # alza i paesi piccoli
S=256
for i in range(1,13):
    t=im[i*S:i*S+S+1]; Image.fromarray(t).save(f'{sys.argv[2]}/n{i}.jpg',quality=84,optimize=True)
