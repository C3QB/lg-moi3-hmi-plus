package moi3.performance;

/**
 * The rows of a tile. Most have the highest value since the HMI started. A car without boost, power or g-force gets the nearest
 * value that it does have: relative boost for boost, engine speed for power or g-force.
 */
final class SportValues {
    static final SportValues NONE=new SportValues(new Row[]{new Row("tile.page.boost",Double.NaN,3,2,"bar",null),
        new Row("tile.page.power",Double.NaN,100,0,"kW",null),new Row("tile.page.gMeter",Double.NaN,1.2,2,"g",null)});
    static final SportValues NO_ENGINE=new SportValues(new Row[]{new Row("tile.page.engineSpeed",Double.NaN,7000,0,"rpm",null),
        new Row("tile.temperature.gearbox",Double.NaN,130,0,"\u00b0C",null),new Row("tile.temperature.coolant",Double.NaN,130,0,"\u00b0C",null)});
    /** The factory converts bar to the pressure unit of the car settings: 0 bar, 1 kPa, 2 psi. */
    private static final String[] UNITS={"bar","kPa","psi"};
    private static final double[] SCALE={1,100,14.50326};
    private static final int[] DECIMALS={2,0,1};
    final Row[] rows;
    private SportValues(Row[] rows){this.rows=rows;}

    static final class Row {
        final String label,unit;final double value,top,max;final int decimals;
        /** A level, such as fuel: no highest value, and a colour when it gets low. */
        final boolean level;
        Row(String label,double value,double max,int decimals,String unit){
            this.label=label;this.value=value;this.max=max;this.decimals=decimals;this.unit=unit;
            level=true;top=0;
        }
        Row(String label,double value,double max,int decimals,String unit,SportValues before){
            level=false;
            this.label=label;this.value=value;this.max=max;this.decimals=decimals;this.unit=unit;
            double top=0;
            if(before!=null)for(Row row:before.rows)if(row.label.equals(label)&&row.unit.equals(unit))top=row.top;
            this.top=value>top?value:top;
        }
    }

    /** For one of the numbers in HomePageSettings; null for a tile without rows. */
    static SportValues read(int tile,CarReadings car,CarLevels levels,int pressureUnit,SportValues before){
        switch(tile){
            case HomePageSettings.SPORT:return read(car,pressureUnit,before);
            case HomePageSettings.ENGINE:return readEngine(car,before);
            case HomePageSettings.TORQUE:return new SportValues(new Row[]{new Row("tile.page.torque",car.torque(),car.maxTorque(),0,"Nm",before),
                new Row("tile.page.power",car.power(),car.maxPower(),0,"kW",before),new Row("tile.page.engineSpeed",car.engineSpeed(),7000,0,"rpm",before)});
            case HomePageSettings.SPEED:return new SportValues(new Row[]{new Row("tile.page.clusterSpeed",car.speed(),car.milesPerHour()?160:250,0,car.milesPerHour()?"mph":"km/h",before),
                new Row("tile.page.accelerator",car.accelerator(),100,0,"%"),new Row("tile.page.brakePressure",car.brake(),100,0,"bar",before)});
            case HomePageSettings.FUEL:
                Row tank=new Row("tile.fuel",levels.tank(),100,0,"%"),range=range(levels.range(false),1000);
                return new SportValues(Double.isNaN(car.oilLevel())?new Row[]{tank,range}:new Row[]{tank,range,new Row("tile.page.engineOilLevel",car.oilLevel()*12.5,100,0,"%")});
            case HomePageSettings.BATTERY:return new SportValues(new Row[]{new Row("tile.page.hvBattery",levels.charge(),100,0,"%"),range(levels.range(true),100),
                new Row("tile.page.chargingCurrent",levels.chargeCurrent(),32,0,"A")});
            case HomePageSettings.CONSUMPTION:return consumption(levels,false);
            case HomePageSettings.ELECTRIC:return consumption(levels,true);
            default:return null;
        }
    }
    private static Row range(CarLevels.Value value,double max){return new Row("tile.page.range",value.number,max,0,value.unit);}
    private static SportValues consumption(CarLevels levels,boolean electric){
        String[] labels={"tile.page.instantConsumption",electric?"tile.page.shortConsumptionSecondary":"tile.page.shortConsumptionPrimary",
            electric?"tile.page.longConsumptionSecondary":"tile.page.longConsumptionPrimary"};
        Row[] rows=new Row[labels.length];
        for(int i=0;i<rows.length;i++){
            CarLevels.Value value=levels.consumption(electric,i);
            rows[i]=new Row(labels[i],value.number,value.unit.startsWith("kWh")?40:value.unit.equals("kW")?50:value.unit.equals("l/h")?10:value.unit.equals("mpg")?80:20,1,value.unit);
        }
        return new SportValues(rows);
    }

    static SportValues read(CarReadings car,int unit,SportValues before){
        if(unit<0||unit>=UNITS.length)unit=0;
        boolean speed=false;
        Row[] rows=new Row[3];
        rows[0]=!car.hasBoost()&&car.hasRelativeBoost()?new Row("tile.page.relativeBoost",car.relativeBoost(),100,0,"%",before):
            new Row("tile.page.boost",car.boost()*SCALE[unit],car.maxBoost()*SCALE[unit],DECIMALS[unit],UNITS[unit],before);
        if(car.hasPower())rows[1]=new Row("tile.page.power",car.power(),car.maxPower(),0,"kW",before);
        else{speed=true;rows[1]=new Row("tile.page.engineSpeed",car.engineSpeed(),7000,0,"rpm",before);}
        rows[2]=car.hasG()||speed?new Row("tile.page.gMeter",car.g(),1.2,2,"g",before):new Row("tile.page.engineSpeed",car.engineSpeed(),7000,0,"rpm",before);
        return new SportValues(rows);
    }

    /** Engine speed, gearbox oil or else engine oil, and coolant. */
    static SportValues readEngine(CarReadings car,SportValues before){
        boolean oil=!car.hasGearboxOil()&&car.hasEngineOil();
        return new SportValues(new Row[]{new Row("tile.page.engineSpeed",car.engineSpeed(),7000,0,"rpm",before),
            temperature(oil?"tile.temperature.oil":"tile.temperature.gearbox",oil?car.engineOil():car.gearboxOil(),car.fahrenheit(),before),
            temperature("tile.temperature.coolant",car.coolant(),car.fahrenheit(),before)});
    }
    private static Row temperature(String label,double celsius,boolean fahrenheit,SportValues before){
        return fahrenheit?new Row(label,celsius*1.8+32,266,0,"\u00b0F",before):new Row(label,celsius,130,0,"\u00b0C",before);
    }

    void fill(ThemeData data){
        data.begin(rows.length==2?ThemeData.ROWS2:ThemeData.ROWS3,rows.length);
        for(int i=0;i<rows.length;i++){
            Row row=rows[i];
            ThemeData.Cell cell=data.cell(i);
            cell.label=TileText.text(row.label);
            cell.text=ThemeData.fixed(row.value,row.decimals,".");
            cell.widest=ThemeData.fixed(row.max,row.decimals,".");
            // The units of consumption are long, so they go under the bar.
            boolean under=row.unit.indexOf('/')>0&&!row.unit.equals("km/h");
            cell.unit=under?"":row.unit;
            if(under)cell.note=row.unit;
            if(row.unit.startsWith("kWh"))cell.widest="-"+cell.widest;
            // Electric consumption is negative while the car recovers energy.
            cell.value=row.value<0?0:row.value;
            cell.min=0;
            cell.max=row.max;
            if(row.level&&row.unit.equals("%")&&!row.label.equals("tile.page.accelerator")&&row.value<=15)cell.color=row.value<=8?ThemePalette.HOT:ThemePalette.WARN;
            if(row.top>0&&data.showMax){cell.peak=row.top;cell.note="max "+ThemeData.fixed(row.top,row.decimals,".");}
        }
    }
}
