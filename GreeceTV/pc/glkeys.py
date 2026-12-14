import json,re,unicodedata,urllib.request,collections
G={'Α':['A'],'Β':['V','B'],'Γ':['G'],'Δ':['D'],'Ε':['E'],'Ζ':['Z'],'Η':['I','E','H'],'Θ':['TH'],'Ι':['I'],'Κ':['K'],'Λ':['L'],'Μ':['M'],'Ν':['N'],'Ξ':['X'],'Ο':['O'],'Π':['P'],'Ρ':['R'],'Σ':['S'],'Τ':['T'],'Υ':['Y','I'],'Φ':['F'],'Χ':['CH','H'],'Ψ':['PS'],'Ω':['O']}
STOP=re.compile(r'\b(HD|FHD|UHD|TV|CHANNEL|LIVE|GR|GREECE|TILEORASI|TILEORASH|TELEVISION)\b')
AL={"STARKENTRIKISELLADAS":"STARKELLADOS","NEAKRITIS":"NEATILEORASIKRITIS","SAT":"SAMIAKI"}
def keys(n):
    b=re.sub(r'\(.*?\)|\[.*?]',' ',n); p=''.join(c for c in unicodedata.normalize('NFD',b) if not unicodedata.combining(c)).upper()
    v=['']
    for c in p: v=[x+o for x in v for o in G.get(c,[c])][:24]
    out=set()
    for x in v:
        c=STOP.sub(' ',re.sub(r'SPOR\b','SPORTS',x)).strip(); c=re.sub(r'^TV|TV$',' ',c)
        k=re.sub('C$','S',re.sub('[^A-Z0-9]','',c))
        if k: out.add(AL.get(k,k))
    return out
