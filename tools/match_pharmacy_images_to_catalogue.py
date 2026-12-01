#!/usr/bin/env python3
"""Rank pharmacy-site image candidates; output is review-only and never auto-approves."""
import argparse, csv, re
from difflib import SequenceMatcher
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
DEFAULT_CANDIDATES=Path("pharmacy_assets/website_product_image_candidates.csv")
DEFAULT_CATALOGUE=ROOT/"app/src/main/assets/egyptian-drugs.csv"
DEFAULT_OUT=Path("pharmacy_assets/catalogue_image_match_review.csv")
STOP={"the","and","for","with","from","medicine","medication","pharmacy","tablet","tablets","capsule","capsules","syrup","cream","gel","drops","drop","solution","suspension","oral","topical","mg","ml","g","gm"}
FORM={"tablet","tablets","capsule","capsules","syrup","cream","ointment","gel","drops","drop","spray","solution","suspension","ampoule","vial","sachet","injection","inhaler"}
STRENGTH=re.compile(r"\\b\\d+(?:\\.\\d+)?\\s*(?:mg|mcg|g|gm|ml|iu|%)\\b",re.I)
PACK=re.compile(r"\\b\\d+\\s*(?:tablets?|tabs?|capsules?|caps?|sachets?|vials?|ampoules?|pieces?|units?)\\b",re.I)
def norm(s): return " ".join(re.sub(r"[^a-z0-9%./]+"," ",(s or "").lower().replace("×","x")).split())
def tokens(s): return [x for x in re.findall(r"[a-z0-9]+",norm(s)) if len(x)>1 and x not in STOP]
def signature(s):
 n=norm(s); return (set(x.replace(" ","") for x in STRENGTH.findall(n)),
   set(x for x in tokens(n) if x in FORM),set(x.replace(" ","") for x in PACK.findall(n)))
def score(candidate, medicine):
 a,b=norm(candidate),norm(medicine); ta,tb=tokens(a),tokens(b)
 if not ta or not tb: return 0.0,"NO_USEFUL_TOKENS"
 overlap=len(set(ta)&set(tb))/len(set(tb)); seq=SequenceMatcher(None,a,b).ratio()
 brand=1.0 if ta[0]==tb[0] else 0.0
 sa,fa,pa=signature(a); sb,fb,pb=signature(b); flags=[]; variant=0
 for left,right,label,weight in ((sa,sb,"STRENGTH",.45),(fa,fb,"DOSAGE_FORM",.35),(pa,pb,"PACK_SIZE",.20)):
  if right:
   if left==right: variant+=weight
   elif left & right: variant+=weight*.45; flags.append(label+"_PARTIAL_MATCH_REVIEW")
   else: flags.append(label+"_MISMATCH_OR_MISSING")
  else: variant+=weight*.5
 value=100*(.42*seq+.38*overlap+.12*brand+.08*variant)
 status="|".join(flags) if flags else ("VERY_CLOSE_NAME_REVIEW_REQUIRED" if seq>=.96 and overlap>=.9 else "REVIEW_REQUIRED")
 return round(value,2),status
def main():
 p=argparse.ArgumentParser()
 p.add_argument("--candidates",type=Path,default=DEFAULT_CANDIDATES)
 p.add_argument("--catalogue",type=Path,default=DEFAULT_CATALOGUE)
 p.add_argument("--output",type=Path,default=DEFAULT_OUT)
 p.add_argument("--top",type=int,default=5); p.add_argument("--minimum-score",type=float,default=35)
 a=p.parse_args()
 for f in (a.candidates,a.catalogue):
  if not f.is_file(): raise SystemExit(f"Missing input file: {f}")
 with a.catalogue.open(encoding="utf-8-sig",newline="") as f: meds=list(csv.DictReader(f))
 if not meds or not {"id","name"}.issubset(meds[0]): raise SystemExit("Catalogue must contain id and name columns.")
 with a.candidates.open(encoding="utf-8-sig",newline="") as f: candidates=list(csv.DictReader(f))
 out=[]
 for item in candidates:
  if not item.get("product_name_candidate") or not item.get("file"): continue
  ranked=[]
  for med in meds:
   value,status=score(item["product_name_candidate"],med.get("name",""))
   if value>=a.minimum_score: ranked.append((value,med,status))
  ranked.sort(key=lambda x:(-x[0],str(x[1].get("id",""))))
  for rank,(value,med,status) in enumerate(ranked[:max(1,a.top)],1):
   out.append({"candidate_rank":rank,"score_0_100":value,"review_status":status,
    "website_product_name":item["product_name_candidate"],"catalogue_record_id":med.get("id",""),
    "catalogue_medicine_name":med.get("name",""),"image_file":item.get("file",""),
    "source_image_url":item.get("source_image_url",""),"product_page":item.get("product_page",""),
    "source_page":item.get("source_page",""),"download_status":item.get("download_status",""),
    "decision":"MANUAL_PACKAGE_IDENTITY_CHECK_REQUIRED"})
 fields=["candidate_rank","score_0_100","review_status","website_product_name","catalogue_record_id",
 "catalogue_medicine_name","image_file","source_image_url","product_page","source_page","download_status","decision"]
 a.output.parent.mkdir(parents=True,exist_ok=True)
 with a.output.open("w",newline="",encoding="utf-8-sig") as f:
  w=csv.DictWriter(f,fieldnames=fields); w.writeheader(); w.writerows(out)
 print(f"Candidates: {len(candidates)}; catalogue records: {len(meds)}; review rows: {len(out)}")
 print("No candidate is automatically approved or added to Android assets.")
if __name__=="__main__": main()
