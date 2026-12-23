"""Mark which skills US job ads ask for: the "in_demand" list of each family in careers.json, from O*NET.

O*NET 31.0 "Software Skills" (called "Technology Skills" before release 30.3) lists, per occupation, the software named
in US job postings and flags it "Hot Technology" (often asked for across occupations) or "In Demand" (often asked for in
this occupation). A catalog option is in a family's in_demand list when O*NET flags it either way for one of the family's
occupations (FAMILY_SOC). O*NET names products with their vendor ("Oracle Java"), so a name matches a catalog option
when the two are equal ignoring case, or through the hand-checked ALIASES table. Products with no clear catalog option,
or more than one, are left out. This is a US signal: the app labels it "In demand in US job ads".

The data is not in the repository. Download the O*NET 31.0 text database from https://www.onetcenter.org/database.html
(db_31_0_text.zip, 13,183,034 bytes, SHA-256 6883548adf5fde64cf6f801b35d15519c9225f2732c3cab0e281c652d16b23a9) and
extract "Software Skills.txt" into ml/onet/ (gitignored). Then, from ml/:
  python onet_demand.py --onet "onet/Software Skills.txt" --app ../app

Only the in_demand arrays in careers.json change; every other byte is kept. Run export_catalog.py first when the
catalog changes: this script only names options that are in skill_catalog.json.

Includes information from the O*NET 31.0 Database by the U.S. Department of Labor, Employment and Training
Administration (USDOL/ETA). Used under the CC BY 4.0 license. The author of PathFinder has modified all or some of this
information. USDOL/ETA has not approved, endorsed, or tested these modifications. O*NET is a trademark of USDOL/ETA.
"""
import argparse
import csv
import hashlib
import json
import os
import re

from export_catalog import COMMON_SKILLS_ARRAY

# O*NET-SOC occupations per family. Mobile developers have no code of their own: they sit inside Software Developers.
FAMILY_SOC = {
    "Web Developer": ["15-1254.00"],                    # Web Developers
    "Data/AI": ["15-2051.00", "15-2051.01"],            # Data Scientists; Business Intelligence Analysts
    "DevOps/Cloud": ["15-1244.00", "15-1299.08"],       # Network and Computer Systems Administrators; Computer Systems Engineers/Architects
    "Systems/Embedded": ["17-2061.00"],                 # Computer Hardware Engineers
    "Game/Graphics": ["15-1255.01"],                    # Video Game Designers
    "Mobile Developer": ["15-1252.00"],                 # Software Developers
}

# O*NET product name -> catalog option, where the two are spelled differently. Checked by hand, one product at a time.
# Left out on purpose: Microsoft Visual Basic (VB6 or VB.NET?), Microsoft Active Server Pages ASP (classic ASP, not
# ASP.NET), Oracle Java 2 Platform Enterprise Edition J2EE, Transact-SQL and Oracle PL/SQL (dialects, not the SQL
# option), Grafana Labs Grafana Cloud and Jenkins CI (no catalog option).
ALIASES = {
    "Amazon Web Services AWS software": "Amazon Web Services (AWS)",
    "Microsoft Azure software": "Microsoft Azure",
    "Oracle Cloud software": "Oracle Cloud Infrastructure (OCI)",
    "Ansible software": "Ansible",
    "IBM Terraform": "Terraform",
    "Red Hat OpenShift": "OpenShift",
    "Splunk Enterprise": "Splunk",
    "Apache Maven": "Maven (build tool)",
    "Bash": "Bash/Shell (all shells)",
    "UNIX Shell": "Bash/Shell (all shells)",
    "Shell script": "Bash/Shell (all shells)",
    "Microsoft PowerShell": "PowerShell",
    "Hypertext markup language HTML": "HTML/CSS",
    "Cascading style sheets CSS": "HTML/CSS",
    "Structured query language SQL": "SQL",
    "Oracle Java": "Java",
    "Microsoft Visual Basic for Applications VBA": "VBA",
    "The MathWorks MATLAB": "MATLAB",
    "Google Angular": "Angular",
    "Microsoft ASP.NET": "ASP.NET",
    "Microsoft .NET Framework": ".NET Framework (1.0 - 4.8)",
    "PyTorch": "Torch/PyTorch",
    "Apache Hadoop": "Hadoop",
    "Oracle Database": "Oracle",
    "Apache Cassandra": "Cassandra",
    "Amazon DynamoDB": "Dynamodb",
    "Unity Technologies Unity": "Unity 3D",
    "Unreal Technology Unreal Engine": "Unreal Engine",
}

IN_DEMAND_AFTER = re.compile(r'\s*,\s*"in_demand"\s*:\s*\[(?:\s*"(?:[^"\\]|\\.)*"\s*,?)*\s*\]')


def load_flagged(path):
    """{O*NET-SOC code: product names flagged Hot Technology or In Demand}, for the codes in FAMILY_SOC only."""
    codes = {code for family_codes in FAMILY_SOC.values() for code in family_codes}
    flagged = {code: set() for code in codes}
    with open(path, encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f, delimiter="\t"):
            code = row["O*NET-SOC Code"]
            if code in flagged and "Y" in (row["Hot Technology"], row["In Demand"]):
                flagged[code].add(row["Workplace Example"])
    return flagged


def in_demand(flagged, catalog_names):
    """{family: catalog options flagged for any of its codes, in catalog order (most popular first)}."""
    by_lower = {name.lower(): name for name in catalog_names}
    result = {}
    for family, codes in FAMILY_SOC.items():
        options = set()
        for code in codes:
            for product in flagged.get(code, ()):
                option = ALIASES.get(product) or by_lower.get(product.lower())
                if option:
                    options.add(option)
        result[family] = [name for name in catalog_names if name in options]
    return result


def unmatched(flagged, catalog_names):
    """Flagged product names that map to no catalog option (what to check by hand when extending ALIASES)."""
    lower = {name.lower() for name in catalog_names}
    names = {product for products in flagged.values() for product in products}
    return sorted(p for p in names if p not in ALIASES and p.lower() not in lower)


def write_in_demand(text, demand):
    """careers.json text with an "in_demand" array right after each family's common_skills array (replaced if one is
    there already), on its own line with the same indent; every other character is left alone."""
    newline = "\r\n" if "\r\n" in text else "\n"
    families = [f["label"] for f in json.loads(text)["families"]]
    missing = sorted(set(families) - set(demand))
    if missing:
        raise ValueError(f"no in_demand list for the careers.json families {missing}")
    for family in families:
        label = re.search(r'"label"\s*:\s*' + re.escape(json.dumps(family)), text)
        array = COMMON_SKILLS_ARRAY.search(text, label.end())
        if array is None:
            raise ValueError(f"no common_skills array after the label {family!r}")
        line_start = text.rfind("\n", 0, array.start()) + 1
        indent = text[line_start:array.start()]
        if indent.strip():
            raise ValueError(f"common_skills of {family!r} does not start its own line")
        new = f",{newline}{indent}\"in_demand\": {json.dumps(demand[family], ensure_ascii=False)}"
        old = IN_DEMAND_AFTER.match(text, array.end())
        text = text[:array.end()] + new + text[old.end() if old else array.end():]
    return text


def sha256(path):
    with open(path, "rb") as f:
        return hashlib.sha256(f.read()).hexdigest()


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("--onet", required=True, help='O*NET 31.0 "Software Skills.txt", e.g. "onet/Software Skills.txt"')
    parser.add_argument("--app", required=True, help="the Android module folder, e.g. ../app")
    args = parser.parse_args(argv)

    assets = os.path.join(args.app, "src", "main", "assets")
    with open(os.path.join(assets, "skill_catalog.json"), encoding="utf-8") as f:
        names = [o["name"] for c in json.load(f)["categories"] for o in c["options"]]
    missing = sorted(set(ALIASES.values()) - set(names))
    if missing:
        raise ValueError(f"ALIASES name options the catalog does not have: {missing}")
    flagged = load_flagged(args.onet)
    demand = in_demand(flagged, names)

    careers_path = os.path.join(assets, "careers.json")
    with open(careers_path, encoding="utf-8", newline="") as f:  # newline="" keeps the file's own line endings
        before = f.read()
    after = write_in_demand(before, demand)
    if after != before:
        with open(careers_path, "w", encoding="utf-8", newline="") as f:
            f.write(after)

    print(f"O*NET file SHA-256 {sha256(args.onet)}")
    for family in json.loads(after)["families"]:
        listed = family["in_demand"]
        build_next = [s for s in family["common_skills"] if s in listed]
        print(f"  {family['label']}: {len(listed)} in demand; of its common skills: {', '.join(build_next) or 'none'}")
    left = unmatched(flagged, names)
    print(f"flagged products with no catalog option ({len(left)}): {', '.join(left)}")


if __name__ == "__main__":
    main()
