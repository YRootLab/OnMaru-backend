import sys,csv,statistics as s
for f in sys.argv[1:]:
 d={}
 for k,i,g,v in csv.reader(open(f)):
  if int(i)>=0:d.setdefault(k+g,[]).append(int(v)/1e6)
 for k,v in d.items():print(k,len(v),s.median(v),max(v))
