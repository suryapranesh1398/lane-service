"""
Generate .drawio diagrams for Lane Service
Diagrams:
  01 - System Architecture
  02 - 5-Stage Pipeline Flow
  03 - 3-Layer Validation Architecture
  04 - Data Model
"""
import os, xml.etree.ElementTree as ET
from xml.dom import minidom

OUTPUT_DIR = os.path.dirname(os.path.abspath(__file__))

def make_model():
    model = ET.Element("mxGraphModel", dx="1422", dy="762", grid="1", gridSize="10",
        guides="1", tooltips="1", connect="1", arrows="1", fold="1", page="1",
        pageScale="1", pageWidth="1654", pageHeight="1169", math="0", shadow="0")
    root = ET.SubElement(model, "root")
    ET.SubElement(root, "mxCell", id="0")
    ET.SubElement(root, "mxCell", id="1", parent="0")
    return model, root

def cell(root, cid, value, style, x, y, w, h, parent="1"):
    c = ET.SubElement(root, "mxCell", id=str(cid), value=value, style=style,
                      vertex="1", parent=parent)
    ET.SubElement(c, "mxGeometry", x=str(x), y=str(y), width=str(w), height=str(h),
                  **{"as": "geometry"})
    return c

def edge(root, eid, value, src, tgt, style="edgeStyle=orthogonalEdgeStyle;html=1;", parent="1"):
    c = ET.SubElement(root, "mxCell", id=str(eid), value=value, style=style,
                      edge="1", source=str(src), target=str(tgt), parent=parent)
    ET.SubElement(c, "mxGeometry", relative="1", **{"as": "geometry"})
    return c

def save(filename, model):
    diagram = ET.Element("diagram", name="Page-1", id="diag-1")
    diagram.append(model)
    mxfile = ET.Element("mxfile", host="app.diagrams.net")
    mxfile.append(diagram)
    raw = ET.tostring(mxfile, encoding="unicode")
    pretty = minidom.parseString(raw).toprettyxml(indent="  ")
    lines = pretty.split("\n"); lines[0] = '<?xml version="1.0" encoding="UTF-8"?>'
    with open(os.path.join(OUTPUT_DIR, filename), "w", encoding="utf-8") as f:
        f.write("\n".join(lines))
    print(f"  Generated: {filename}")

S = {
    "title":    "text;html=1;strokeColor=none;fillColor=none;align=center;verticalAlign=middle;whiteSpace=wrap;fontSize=16;fontStyle=1;",
    "blue":     "rounded=1;whiteSpace=wrap;html=1;fontSize=11;fontStyle=1;fillColor=#1565C0;fontColor=#ffffff;strokeColor=#0D47A1;",
    "teal":     "rounded=1;whiteSpace=wrap;html=1;fontSize=11;fontStyle=1;fillColor=#00695C;fontColor=#ffffff;strokeColor=#004D40;",
    "green":    "rounded=1;whiteSpace=wrap;html=1;fontSize=11;fontStyle=1;fillColor=#2E7D32;fontColor=#ffffff;strokeColor=#1B5E20;",
    "orange":   "rounded=1;whiteSpace=wrap;html=1;fontSize=11;fontStyle=1;fillColor=#E65100;fontColor=#ffffff;strokeColor=#BF360C;",
    "purple":   "rounded=1;whiteSpace=wrap;html=1;fontSize=11;fontStyle=1;fillColor=#4A148C;fontColor=#ffffff;strokeColor=#311B92;",
    "dark":     "rounded=1;whiteSpace=wrap;html=1;fontSize=11;fontStyle=1;fillColor=#37474F;fontColor=#ffffff;strokeColor=#263238;",
    "red":      "rounded=1;whiteSpace=wrap;html=1;fontSize=11;fontStyle=1;fillColor=#B71C1C;fontColor=#ffffff;strokeColor=#7F0000;",
    "amber":    "rounded=1;whiteSpace=wrap;html=1;fontSize=11;fontStyle=1;fillColor=#FF6F00;fontColor=#ffffff;strokeColor=#E65100;",
    "indigo":   "rounded=1;whiteSpace=wrap;html=1;fontSize=11;fontStyle=1;fillColor=#283593;fontColor=#ffffff;strokeColor=#1A237E;",
    "grey":     "rounded=1;whiteSpace=wrap;html=1;fontSize=11;fontStyle=1;fillColor=#546E7A;fontColor=#ffffff;strokeColor=#37474F;",
    "lightgrey":"rounded=1;whiteSpace=wrap;html=1;fontSize=10;fillColor=#CFD8DC;fontColor=#263238;strokeColor=#90A4AE;",
    "cyan":     "rounded=1;whiteSpace=wrap;html=1;fontSize=11;fontStyle=1;fillColor=#006064;fontColor=#ffffff;strokeColor=#004D40;",
    "sw_blue":  "swimlane;startSize=30;fillColor=#1565C0;fontColor=#ffffff;strokeColor=#0D47A1;fontSize=12;fontStyle=1;",
    "sw_teal":  "swimlane;startSize=30;fillColor=#00695C;fontColor=#ffffff;strokeColor=#004D40;fontSize=12;fontStyle=1;",
    "sw_green": "swimlane;startSize=30;fillColor=#2E7D32;fontColor=#ffffff;strokeColor=#1B5E20;fontSize=12;fontStyle=1;",
    "sw_orange":"swimlane;startSize=30;fillColor=#E65100;fontColor=#ffffff;strokeColor=#BF360C;fontSize=12;fontStyle=1;",
    "sw_purple":"swimlane;startSize=30;fillColor=#4A148C;fontColor=#ffffff;strokeColor=#311B92;fontSize=12;fontStyle=1;",
    "sw_dark":  "swimlane;startSize=30;fillColor=#37474F;fontColor=#ffffff;strokeColor=#263238;fontSize=12;fontStyle=1;",
    "sw_amber": "swimlane;startSize=30;fillColor=#FF6F00;fontColor=#ffffff;strokeColor=#E65100;fontSize=12;fontStyle=1;",
    "sw_indigo":"swimlane;startSize=30;fillColor=#283593;fontColor=#ffffff;strokeColor=#1A237E;fontSize=12;fontStyle=1;",
    "sw_cyan":  "swimlane;startSize=30;fillColor=#006064;fontColor=#ffffff;strokeColor=#004D40;fontSize=12;fontStyle=1;",
    "diamond":  "rhombus;whiteSpace=wrap;html=1;fontSize=10;fillColor=#37474F;fontColor=#ffffff;strokeColor=#263238;",
    "db":       "shape=mxgraph.flowchart.database;whiteSpace=wrap;html=1;fillColor=#00695C;fontColor=#ffffff;strokeColor=#004D40;fontSize=10;",
    "border_b": "rounded=1;whiteSpace=wrap;html=1;fillColor=#E3F2FD;strokeColor=#1565C0;strokeWidth=2;fontSize=11;fontStyle=1;verticalAlign=top;fontColor=#0D47A1;",
    "e_std":    "edgeStyle=orthogonalEdgeStyle;html=1;",
    "e_dash":   "edgeStyle=orthogonalEdgeStyle;html=1;dashed=1;strokeColor=#78909C;",
    "e_bold":   "edgeStyle=orthogonalEdgeStyle;html=1;strokeWidth=2;strokeColor=#1565C0;",
    "e_red":    "edgeStyle=orthogonalEdgeStyle;html=1;strokeColor=#B71C1C;",
    "e_green":  "edgeStyle=orthogonalEdgeStyle;html=1;strokeColor=#2E7D32;",
}

# ── DIAGRAM 01: System Architecture ──────────────────────────────────────────
def diag_01():
    model, r = make_model(); i = 10
    cell(r,i,"Lane Service – System Architecture",S["title"],200,10,1250,40); i+=1

    cell(r,i,"CLIENT LAYER",S["sw_blue"],40,60,1560,90); i+=1
    cl_ids=[]
    for k,(lbl,sty) in enumerate([("REST API Client\nPOST/GET /api/lanes",S["blue"]),
                                    ("RabbitMQ\nlane.ingest.queue",S["dark"]),
                                    ("Order Service\nLane availability check",S["orange"])]):
        cl_ids.append(i); cell(r,i,lbl,sty,80+k*490,75,400,55); i+=1

    cell(r,i,"LANE SERVICE (port 8082)",S["border_b"],40,190,1560,520); i+=1

    core=[("LaneController\n(REST)\n─────────────\nPOST /api/lanes\nGET /api/lanes\nGET /api/lanes/{id}\nGET /api/lanes/facility/{id}\nPUT /api/lanes/{id}\nDELETE /api/lanes/{id}",S["blue"],60,220,310,400),
          ("LaneService\n(Business Logic)\n─────────────\ncreateLane()\nupdateLane()\nvalidateCapacity()\nlookupByFacility()\ncrossServiceCheck()",S["teal"],420,220,310,400),
          ("LaneIngestComponent\n(Pipeline Entry)\n─────────────\nRule Engine:\nselect pipeline\nby laneType/org\nCreate EntityTracking\nRoute → validation",S["orange"],780,220,310,400),
          ("LaneValidationComponent\n(Pipeline Stage 2)\n─────────────\nLayer 1: Schema\nLayer 2: Business\n  org/facility/country\n  cross-service check\nLayer 3: Rule Engine",S["purple"],1140,220,380,400)]
    core_ids=[]
    for lbl,sty,cx,cy,cw,ch in core:
        core_ids.append(i); cell(r,i,lbl,sty,cx,cy,cw,ch); i+=1

    edge(r,i,"",core_ids[0],core_ids[1],S["e_bold"]); i+=1
    edge(r,i,"pipeline\nentry",core_ids[1],core_ids[2],S["e_bold"]); i+=1

    cell(r,i,"SEDA PIPELINE STAGES 3-5",S["sw_teal"],40,750,1560,130); i+=1
    p_ids=[]
    for k,lbl in enumerate(["LaneEnrichComponent\n(STAGE 3 – ENRICH)",
                              "LanePersistentComponent\n(STAGE 4 – PERSIST)",
                              "LaneEventComponent\n(STAGE 5 – EVENTS)"]):
        p_ids.append(i); cell(r,i,lbl,S["teal"],80+k*495,770,440,90); i+=1
    for k in range(len(p_ids)-1):
        edge(r,i,"",p_ids[k],p_ids[k+1],S["e_bold"]); i+=1

    cell(r,i,"INFRASTRUCTURE",S["sw_dark"],40,920,1560,100); i+=1
    for k,(lbl,sty) in enumerate([("MongoDB\nlanes collection",S["db"]),
                                    ("RabbitMQ\nQueues+DLQ",S["dark"]),
                                    ("Pipeline Framework",S["grey"]),
                                    ("Facility Service\n(HTTP/REST)",S["teal"]),
                                    ("Organization Svc\n(HTTP/REST)",S["orange"])]):
        cell(r,i,lbl,sty,80+k*290,935,260,65); i+=1

    edge(r,i,"POST",cl_ids[0],core_ids[0],S["e_std"]); i+=1
    edge(r,i,"enqueue",cl_ids[1],core_ids[2],S["e_std"]); i+=1

    save("01_System_Architecture.drawio", model)

# ── DIAGRAM 02: Pipeline Flow ─────────────────────────────────────────────────
def diag_02():
    model, r = make_model(); i = 10
    cell(r,i,"Lane Service – 5-Stage Pipeline Flow",S["title"],200,10,1300,40); i+=1

    stages=[
        ("STAGE 1\nLaneIngestComponent",S["sw_teal"],
         "Source Queue:\nlane.ingest.queue\n\n"
         "PRE:\n• Rule Engine selects pipeline\n  based on laneType, org, region\n\n"
         "PROCESS:\n• Create EntityTracking record\n• Stamp _pipelineId on payload\n"
         "• Record ingest timestamp\n\n"
         "POST:\n• Publish to lane.validation.queue"),
        ("STAGE 2\nLaneValidationComponent",S["sw_blue"],
         "Source Queue:\nlane.validation.queue\n\n"
         "Layer 1 – Schema Validation:\n• MetadataValidator\n  (required/type/length/regex)\n\n"
         "Layer 2 – Business Validation:\n• LaneValidationService\n  Org existence (OrgService)\n"
         "  Facility existence (FacilityService)\n  Country codes (CountryService)\n"
         "  Graceful degradation on timeout\n\n"
         "Layer 3 – Rule Engine:\n• MongoDB-configured rules\n  capacity constraints\n  operational rules\n\n"
         "FAIL: DLQ + VALIDATION_FAILED"),
        ("STAGE 3\nLaneEnrichComponent",S["sw_green"],
         "Source Queue:\nlane.enrichment.queue\n\n"
         "PROCESS:\n• Fetch facility operating hours\n• Compute transit options\n"
         "• Set allTransitOptions field\n  (injected into eligibility grid)\n"
         "• Apply enrichment rules:\n  SET_FIELD / SET_ATTRIBUTE\n"
         "• Calculate capacity utilization\n• Add carrier eligibility flags\n\n"
         "POST:\n• Publish to lane.persist.queue"),
        ("STAGE 4\nLanePersistentComponent",S["sw_orange"],
         "Source Queue:\nlane.persist.queue\n\n"
         "PROCESS:\n• Upsert Lane to MongoDB\n  (idempotent by laneCode+org)\n"
         "• Update EntityTracking\n• Set status = PERSISTED\n\n"
         "Grid Sync:\n• Send lane data to grid-service\n"
         "  via location_eligibility_grid update\n"
         "  (allTransitOptions per lane doc)\n\n"
         "POST:\n• Publish to lane.event.queue"),
        ("STAGE 5\nLaneEventComponent",S["sw_purple"],
         "Source Queue:\nlane.event.queue\n\n"
         "PROCESS:\n• Emit lane-created/updated event\n• Notify grid-service\n"
         "  (update LocationEligibilityGrid)\n"
         "• Notify order-service if active\n"
         "• status → COMPLETED\n\n"
         "Terminal Stage"),
    ]

    stg_ids=[]
    for k,(tlbl,tsty,clbl) in enumerate(stages):
        stg_ids.append(i)
        cell(r,i,tlbl,tsty,40+k*315,60,300,800); i+=1
        cell(r,i,clbl,S["lightgrey"],60+k*315,110,260,700); i+=1

    queues=["lane.ingest.queue","lane.validation.queue","lane.enrichment.queue",
            "lane.persist.queue","lane.event.queue"]
    for k,q in enumerate(queues):
        cell(r,i,q,S["purple"],40+k*315,880,300,50); i+=1

    dlq=i; cell(r,i,"Dead Letter Queue\n(DLQ)",S["red"],590,960,300,50); i+=1
    edge(r,i,"on failure",stg_ids[1],dlq,S["e_red"]); i+=1

    for k in range(len(stg_ids)-1):
        edge(r,i,"",stg_ids[k],stg_ids[k+1],
             "edgeStyle=orthogonalEdgeStyle;html=1;strokeWidth=2;strokeColor=#4A148C;"); i+=1

    save("02_Pipeline_Flow.drawio", model)

# ── DIAGRAM 03: 3-Layer Validation Architecture ──────────────────────────────
def diag_03():
    model, r = make_model(); i = 10
    cell(r,i,"Lane Service – 3-Layer Validation Architecture",S["title"],200,10,1300,40); i+=1

    cell(r,i,"LaneValidationComponent\n(Entry Point)\n───────────────────────\nReceives: LanePayload\nCoordinates 3 layers sequentially\nAny FAIL → DLQ + VALIDATION_FAILED",
         S["indigo"],620,60,400,120); vc=i; i+=1

    # Layer 1
    cell(r,i,"LAYER 1 – SCHEMA VALIDATION (MetadataValidator)",S["sw_blue"],40,220,1560,180); i+=1
    l1=[("Required Fields\nlaneCode, laneType\nfacilityCode, orgId",S["blue"],60,260),
        ("Type Validation\nString / Integer\nEnum values",S["blue"],400,260),
        ("Length / Range\nmax lengths\nmin capacity",S["blue"],740,260),
        ("Pattern / Regex\nlaneCode format\ncountryCode ISO",S["blue"],1080,260),
        ("Enum Validation\nlaneType: PICKING\nPACKING STORAGE\nRECEIVING SHIPPING\nCROSS_DOCK STAGING",S["teal"],1400,260)]
    for lbl,sty,lx,ly in l1:
        cell(r,i,lbl,sty,lx,ly,300,120); i+=1

    # Layer 2
    cell(r,i,"LAYER 2 – BUSINESS VALIDATION (LaneValidationService + Cross-Service)",S["sw_orange"],40,440,1560,220); i+=1
    l2=[("Organization Validation\nOrgService.exists(orgId)\nHTTP GET /organizations/{id}\nGraceful degradation: PASS\non timeout/5xx",S["orange"],60,480),
        ("Facility Validation\nFacilityService.getByCode(\n  facilityCode)\nHTTP GET /facilities/code/{c}\nCheck ACTIVE status\nGraceful degradation: PASS",S["amber"],440,480),
        ("Country Code\nValidation\nCountryService.isValid(\n  countryCode)\nISO 3166-1 alpha-2\nGraceful degradation: PASS",S["orange"],820,480),
        ("Capacity Constraints\nLane capacity ≤\nFacility capacity\nCheck lane count per\nfacility by type\nHard constraint: FAIL",S["red"],1200,480)]
    for lbl,sty,lx,ly in l2:
        cell(r,i,lbl,sty,lx,ly,330,160); i+=1

    cell(r,i,"⚠  GRACEFUL DEGRADATION POLICY: If external service is unavailable (timeout, 5xx), validation for that check is PASSED.\n"
         "This ensures eventual consistency: lanes pass with partial validation, then re-checked later by re-processing pipeline.\n"
         "Hard constraints (capacity, duplicate lane codes) always fail regardless.",
         S["lightgrey"],40,680,1560,50); i+=1

    # Layer 3
    cell(r,i,"LAYER 3 – RULE ENGINE VALIDATION (MongoDB Rules)",S["sw_teal"],40,760,1560,200); i+=1
    l3=[("Operational Rules\nNo MAINTENANCE lanes\nfor new orders\nHoliday/schedule rules",S["teal"],60,800),
        ("Capacity Rules\nMin capacity threshold\nMax lanes per facility\nLane density rules",S["teal"],440,800),
        ("Routing Rules\nCarrier eligibility\nWeight limits per lane\nDim/weight threshold",S["teal"],820,800),
        ("Region Rules\nCountry-specific\noperational rules\nTax zone compliance",S["teal"],1200,800)]
    for lbl,sty,lx,ly in l3:
        cell(r,i,lbl,sty,lx,ly,330,140); i+=1

    # Result
    dg=i; cell(r,i,"VALIDATION RESULT",S["diamond"],720,990,200,60); i+=1
    cell(r,i,"PASS\nRoute to enrichment queue\nstatus = IN_PROGRESS",S["green"],400,1090,300,60); i+=1
    cell(r,i,"FAIL\nRoute to DLQ\nstatus = VALIDATION_FAILED\nStore error details",S["red"],900,1090,350,60); i+=1

    edge(r,i,"",vc,i-10,S["e_bold"]); i+=1

    save("03_Validation_Architecture.drawio", model)

# ── DIAGRAM 04: Data Model ────────────────────────────────────────────────────
def diag_04():
    model, r = make_model(); i = 10
    cell(r,i,"Lane Service – Data Model",S["title"],200,10,1250,40); i+=1

    cell(r,i,"Lane (MongoDB: lanes)\n────────────────────────────────\n"
         "id: ObjectId\nlaneCode: String (unique/org)\nlaneName: String\nlaneType: LaneType\n  PICKING | PACKING | STORAGE\n  RECEIVING | SHIPPING\n  CROSS_DOCK | STAGING\nfacilityCode: String (FK)\norganizationId: String\nstatus: LaneStatus\n  ACTIVE | INACTIVE | MAINTENANCE | FULL\ncapacity: Integer\ncurrentLoad: Integer\ncountryCode: String\nallTransitOptions: List<TransitOption>\n  [injected into eligibility grid]\noperationalHours: Map<String,String>\n_pipelineId: String\n_entityTrackingId: String\ncreatedAt: Instant\nupdatedAt: Instant",
         S["blue"],40,60,480,620); lane_id=i; i+=1

    cell(r,i,"LaneRequest (DTO)\n────────────────────────────────\n"
         "laneCode: String\nlaneName: String\nlaneType: String\nfacilityCode: String\norganizationId: String\nstatus: String\ncapacity: Integer\ncountryCode: String\nadditional: Map<String,Object>",
         S["teal"],580,60,360,260); i+=1

    cell(r,i,"TransitOption\n────────────────────────────────\n"
         "carrierId: String\nserviceLevel: String\nleadTimeDays: Integer\ncutoffTime: String\neligibleZones: List<String>",
         S["green"],580,360,360,180); i+=1

    cell(r,i,"LaneType (enum)\n────────────────────────────────\n"
         "PICKING\nPACKING\nSTORAGE\nRECEIVING\nSHIPPING\nCROSS_DOCK\nSTAGING",
         S["amber"],580,580,360,200); i+=1

    cell(r,i,"LaneStatus (enum)\n────────────────────────────────\n"
         "ACTIVE\nINACTIVE\nMAINTENANCE\nFULL",
         S["orange"],1000,60,320,140); i+=1

    cell(r,i,"EntityTracking\n────────────────────────────────\n"
         "entityType: LANE\npipelineId: String\ncurrentStage: String\nstatus: IN_PROGRESS|COMPLETED|FAILED\nstageHistory: List<StageEvent>\nstartedAt: Instant",
         S["purple"],1000,240,320,220); i+=1

    cell(r,i,"LocationEligibilityGrid\n(grid-service collection)\n────────────────────────────────\n"
         "facilityId: String\nlaneId: String\n  [per lane document]\nallTransitOptions: [...]\n  [sourced from LaneEnrichment]",
         S["dark"],1000,500,320,200); i+=1

    cell(r,i,"Validation notes:\n"
         "• laneCode must be unique per organizationId\n"
         "• facilityCode must reference ACTIVE facility\n"
         "• capacity must be ≥ currentLoad\n"
         "• MAINTENANCE lanes blocked for new order routing",
         S["lightgrey"],40,720,480,120); i+=1

    save("04_Data_Model.drawio", model)

if __name__ == "__main__":
    os.makedirs(OUTPUT_DIR, exist_ok=True)
    print(f"Output: {OUTPUT_DIR}\n")
    diag_01(); diag_02(); diag_03(); diag_04()
    print("\nAll 4 lane-service .drawio files generated.")
