import sys
from PIL import Image
out,*n=sys.argv[1:]; a=[Image.open('shots/'+x+'.png').convert('RGB').resize((960,540),Image.LANCZOS) for x in n]
m=Image.new('RGB',(1920,540*((len(a)+1)//2)))
for i,x in enumerate(a): m.paste(x,(i%2*960,i//2*540))
m.save(out)
