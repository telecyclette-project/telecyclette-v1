# Telecyclette v1

Public source monorepo for the original Telecyclette system, assembled from the published component repositories of the Telecyclette project.

| Folder | Component |
| --- | --- |
| `camera/` | Ricoh THETA Z1 application |
| `smartphone/` | Android cyclist application |
| `server/` | Signaling server and browser test clients |
| `vr/` | Unity indoor client |

The initial `main` snapshot contains only the code available in the four public component repositories. `SOURCE_REVISIONS.json` records their URLs and exact revisions. Original public component branches retain their original commit IDs under component prefixes.

The active Unity project is `vr/StreamingTelecyclette`. Open the Android applications from their component folders. Refer to the component READMEs for their existing requirements and setup instructions. Install Git LFS and run `git lfs pull` after cloning so historical Unity package assets are available.

Published distributions and their installation notes can be attached to this repository's releases. The initial import records the published source state and does not certify a newly tested release.
