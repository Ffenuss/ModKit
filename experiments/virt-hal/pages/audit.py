import sys,zipfile,subprocess,tempfile,hashlib
with zipfile.ZipFile(sys.argv[1]) as z:
    libs=[i for i in z.infolist() if i.filename.endswith(".so")]
    assert libs and len({i.filename for i in libs})==len(libs)
    for i in libs:
        with tempfile.NamedTemporaryFile() as f:
            data=z.read(i)
            f.write(data);f.flush()
            lines=subprocess.check_output(["readelf","-Wl",f.name],text=True).splitlines()
            loads=[];relro=[]
            print(i.filename,hashlib.sha256(data).hexdigest(),"compression",i.compress_type)
            for line in lines:
                t=line.split()
                if not t or t[0] not in ("LOAD","GNU_RELRO"):continue
                print(line)
                off,va,_,size,mem=map(lambda s:int(s,16),t[1:6])
                if t[0]=="LOAD":
                    assert int(t[-1],16)>=16384 and (va-off)%16384==0
                    loads.append((va,va+mem,"W" in line))
                else:relro.append((va,va+mem))
            assert loads and len(relro)==1
            start,end=relro[0]
            assert end>start
            for page in (4096,16384):
                low=start//page*page
                high=(end+page-1)//page*page
                owners=[l for l in loads if l[0]<high and l[1]>low]
                print("RELRO",page,hex(low),hex(high),owners)
                # Bionic mprotect operates on pages. No mutable data can share them.
                assert len(owners)==1 and owners[0]==(start,end,True)
